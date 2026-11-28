#!/usr/bin/env bash
# Creates a dedicated sending subdomain (e.g. mail.example.com) for a domain you own:
#   * registers it as an Amazon SES identity with Easy DKIM (2048-bit)
#   * configures a custom MAIL FROM domain (bounce.mail.example.com)
#   * upserts every required DNS record in Cloudflare (DKIM, SPF, DMARC, MAIL FROM MX/SPF)
#   * optionally waits until SES reports the identity as verified
#
# Required env:
#   DOMAIN                 apex domain you own, e.g. example.com
#   CF_API_TOKEN           Cloudflare API token with Zone:Read + DNS:Edit on that zone
#   AWS credentials + AWS_REGION (standard AWS CLI env)
# Optional env:
#   SUBDOMAIN_PREFIX       default "mail"
#   DMARC_POLICY           none | quarantine | reject (default "none")
#   DMARC_RUA              address for aggregate reports (default: none)
#   WAIT_FOR_VERIFICATION  true | false (default "true")
#   VERIFY_TIMEOUT_SECONDS default 1200
#   DRY_RUN                true | false (default "false") – print DNS changes, don't apply
set -euo pipefail

: "${DOMAIN:?DOMAIN is required}"
: "${CF_API_TOKEN:?CF_API_TOKEN is required}"
: "${AWS_REGION:?AWS_REGION is required}"
SUBDOMAIN_PREFIX="${SUBDOMAIN_PREFIX:-mail}"
DMARC_POLICY="${DMARC_POLICY:-none}"
DMARC_RUA="${DMARC_RUA:-}"
WAIT_FOR_VERIFICATION="${WAIT_FOR_VERIFICATION:-true}"
VERIFY_TIMEOUT_SECONDS="${VERIFY_TIMEOUT_SECONDS:-1200}"
DRY_RUN="${DRY_RUN:-false}"

CF_API="https://api.cloudflare.com/client/v4"

log()  { printf '\033[1;34m==>\033[0m %s\n' "$*"; }
warn() { printf '\033[1;33mWARN:\033[0m %s\n' "$*" >&2; }
die()  { printf '\033[1;31mERROR:\033[0m %s\n' "$*" >&2; exit 1; }

# ---------- input validation ----------
DOMAIN="$(echo "$DOMAIN" | tr '[:upper:]' '[:lower:]' | sed -e 's#^https\?://##' -e 's#/.*$##' -e 's/\.$//')"
label_re='[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?'
[[ "$DOMAIN" =~ ^(${label_re}\.)+[a-z]{2,63}$ ]] || die "'$DOMAIN' is not a valid domain name"
[[ "$SUBDOMAIN_PREFIX" =~ ^${label_re}$ ]]       || die "'$SUBDOMAIN_PREFIX' is not a valid subdomain label"
[[ "$DMARC_POLICY" =~ ^(none|quarantine|reject)$ ]] || die "DMARC_POLICY must be none, quarantine or reject"

SENDING_DOMAIN="${SUBDOMAIN_PREFIX}.${DOMAIN}"
MAIL_FROM_DOMAIN="bounce.${SENDING_DOMAIN}"
log "Sending domain:   $SENDING_DOMAIN"
log "MAIL FROM domain: $MAIL_FROM_DOMAIN"
log "SES region:       $AWS_REGION"

# ---------- Cloudflare helpers ----------
cf() { # cf METHOD PATH [JSON_BODY]
  local method="$1" path="$2" body="${3:-}" resp
  if [[ -n "$body" ]]; then
    resp="$(curl -sS -X "$method" "$CF_API$path" -H "Authorization: Bearer $CF_API_TOKEN" \
              -H 'Content-Type: application/json' --data "$body")"
  else
    resp="$(curl -sS -X "$method" "$CF_API$path" -H "Authorization: Bearer $CF_API_TOKEN")"
  fi
  if [[ "$(jq -r '.success' <<<"$resp")" != "true" ]]; then
    die "Cloudflare $method $path failed: $(jq -c '.errors' <<<"$resp")"
  fi
  printf '%s' "$resp"
}

# Find the zone that owns $DOMAIN (walks up labels, so DOMAIN may itself be a subdomain of the zone).
find_zone_id() {
  local candidate="$DOMAIN" id
  while [[ "$candidate" == *.* ]]; do
    id="$(cf GET "/zones?name=${candidate}&status=active" | jq -r '.result[0].id // empty')"
    if [[ -n "$id" ]]; then ZONE_NAME="$candidate"; ZONE_ID="$id"; return 0; fi
    candidate="${candidate#*.}"
  done
  die "No active Cloudflare zone found for $DOMAIN (does the token have Zone:Read on it?)"
}

# upsert_record TYPE NAME CONTENT [PRIORITY] [MATCH_PREFIX]
# For TXT records MATCH_PREFIX (e.g. "v=spf1") selects which existing record to replace,
# so unrelated TXT records at the same name are left alone.
upsert_record() {
  local type="$1" name="$2" content="$3" priority="${4:-}" match="${5:-}"
  local existing body id current
  existing="$(cf GET "/zones/${ZONE_ID}/dns_records?type=${type}&name=${name}&per_page=100")"
  if [[ -n "$match" ]]; then
    id="$(jq -r --arg m "$match" \
          '[.result[] | select((.content | ltrimstr("\"")) | startswith($m))][0].id // empty' <<<"$existing")"
  else
    id="$(jq -r '.result[0].id // empty' <<<"$existing")"
  fi

  body="$(jq -nc --arg t "$type" --arg n "$name" --arg c "$content" --arg p "$priority" \
          '{type:$t, name:$n, content:$c, ttl:1, comment:"email sending subdomain (managed by workflow)"}
           + (if $t == "CNAME" then {proxied:false} else {} end)
           + (if $p != "" then {priority:($p|tonumber)} else {} end)')"

  if [[ -n "$id" ]]; then
    current="$(jq -r --arg id "$id" '.result[] | select(.id==$id) | .content | ltrimstr("\"") | rtrimstr("\"")' <<<"$existing")"
    if [[ "$current" == "$content" ]]; then
      log "  = $type $name already correct"
      return
    fi
    log "  ~ $type $name: '$current' -> '$content'"
    [[ "$DRY_RUN" == "true" ]] || cf PUT "/zones/${ZONE_ID}/dns_records/${id}" "$body" >/dev/null
  else
    log "  + $type $name -> $content${priority:+ (priority $priority)}"
    [[ "$DRY_RUN" == "true" ]] || cf POST "/zones/${ZONE_ID}/dns_records" "$body" >/dev/null
  fi
}

# ---------- SES ----------
ses_identity() {
  local out
  if out="$(aws sesv2 get-email-identity --email-identity "$SENDING_DOMAIN" 2>/dev/null)"; then
    log "SES identity $SENDING_DOMAIN already exists"
  elif [[ "$DRY_RUN" == "true" ]]; then
    warn "DRY_RUN: SES identity does not exist yet; DKIM records will use placeholder tokens"
    out='{"DkimAttributes":{"Tokens":["<token1>","<token2>","<token3>"]}}'
  else
    log "Creating SES identity $SENDING_DOMAIN (Easy DKIM, RSA 2048)"
    out="$(aws sesv2 create-email-identity --email-identity "$SENDING_DOMAIN" \
             --dkim-signing-attributes NextSigningKeyLength=RSA_2048_BIT)"
  fi
  mapfile -t DKIM_TOKENS < <(jq -r '.DkimAttributes.Tokens[]' <<<"$out")
  [[ ${#DKIM_TOKENS[@]} -gt 0 ]] || die "SES returned no DKIM tokens for $SENDING_DOMAIN"

  if [[ "$DRY_RUN" != "true" ]]; then
    log "Setting custom MAIL FROM domain $MAIL_FROM_DOMAIN"
    aws sesv2 put-email-identity-mail-from-attributes --email-identity "$SENDING_DOMAIN" \
      --mail-from-domain "$MAIL_FROM_DOMAIN" --behavior-on-mx-failure USE_DEFAULT_VALUE
  fi
}

# ---------- main ----------
command -v jq  >/dev/null || die "jq is required"
command -v aws >/dev/null || die "aws CLI is required"
[[ "$DRY_RUN" == "true" ]] && warn "DRY RUN – no changes will be made"

find_zone_id
log "Cloudflare zone: $ZONE_NAME ($ZONE_ID)"

ses_identity

log "Upserting DNS records"
for t in "${DKIM_TOKENS[@]}"; do
  upsert_record CNAME "${t}._domainkey.${SENDING_DOMAIN}" "${t}.dkim.amazonses.com"
done
upsert_record TXT "$SENDING_DOMAIN"   "v=spf1 include:amazonses.com -all" "" "v=spf1"
upsert_record MX  "$MAIL_FROM_DOMAIN" "feedback-smtp.${AWS_REGION}.amazonses.com" 10
upsert_record TXT "$MAIL_FROM_DOMAIN" "v=spf1 include:amazonses.com -all" "" "v=spf1"
dmarc="v=DMARC1; p=${DMARC_POLICY}; adkim=s; aspf=s"
[[ -n "$DMARC_RUA" ]] && dmarc+="; rua=mailto:${DMARC_RUA}"
upsert_record TXT "_dmarc.${SENDING_DOMAIN}" "$dmarc" "" "v=DMARC1"

status="SKIPPED"
if [[ "$DRY_RUN" != "true" && "$WAIT_FOR_VERIFICATION" == "true" ]]; then
  log "Waiting up to ${VERIFY_TIMEOUT_SECONDS}s for SES to verify $SENDING_DOMAIN"
  deadline=$(( $(date +%s) + VERIFY_TIMEOUT_SECONDS ))
  while :; do
    info="$(aws sesv2 get-email-identity --email-identity "$SENDING_DOMAIN")"
    dkim="$(jq -r '.DkimAttributes.Status' <<<"$info")"
    mailfrom="$(jq -r '.MailFromAttributes.MailFromDomainStatus // "n/a"' <<<"$info")"
    log "  DKIM: $dkim | MAIL FROM: $mailfrom"
    if [[ "$dkim" == "SUCCESS" && "$mailfrom" == "SUCCESS" ]]; then status="VERIFIED"; break; fi
    if [[ "$dkim" == "FAILED" ]]; then status="FAILED"; break; fi
    if (( $(date +%s) >= deadline )); then status="PENDING"; break; fi
    sleep 30
  done
fi

sandbox="unknown"
if [[ "$DRY_RUN" != "true" ]]; then
  sandbox="$(aws sesv2 get-account --query 'ProductionAccessEnabled' --output text 2>/dev/null || echo unknown)"
fi

# ---------- summary ----------
summary="${GITHUB_STEP_SUMMARY:-/dev/stdout}"
{
  echo "## Email sending subdomain: \`$SENDING_DOMAIN\`"
  echo
  echo "| | |"
  echo "|---|---|"
  echo "| Cloudflare zone | \`$ZONE_NAME\` |"
  echo "| SES region | \`$AWS_REGION\` |"
  echo "| MAIL FROM | \`$MAIL_FROM_DOMAIN\` |"
  echo "| DMARC | \`$dmarc\` |"
  echo "| Verification | **$status** |"
  echo "| SES production access | \`$sandbox\` |"
  echo "| Dry run | \`$DRY_RUN\` |"
  echo
  echo "Send from any address \`@$SENDING_DOMAIN\`, e.g. \`noreply@$SENDING_DOMAIN\`."
  if [[ "$sandbox" == "False" ]]; then
    echo
    echo "> Your SES account is still in the **sandbox**: you can only send to verified recipients."
    echo "> Request production access in the SES console to send to anyone."
  fi
} >>"$summary"

[[ "$status" == "FAILED" ]] && die "SES DKIM verification failed for $SENDING_DOMAIN"
[[ "$status" == "PENDING" ]] && warn "Not verified yet – DNS can take a while; re-run later to check."
log "Done."
