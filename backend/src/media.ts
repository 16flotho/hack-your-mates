export interface MediaEntry {
  data: ArrayBuffer;
  contentType: string;
  metadata?: Record<string, string>;
}

export async function putMedia(
  kv: KVNamespace,
  key: string,
  data: ArrayBuffer,
  contentType: string,
  extraMetadata?: Record<string, string>,
): Promise<void> {
  await kv.put(key, data, {
    metadata: { ...extraMetadata, contentType },
  });
}

export async function getMedia(
  kv: KVNamespace,
  key: string,
): Promise<MediaEntry | null> {
  const result = await kv.getWithMetadata<Record<string, string>>(key, {
    type: "arrayBuffer",
  });
  if (!result.value) {
    return null;
  }
  const metadata = result.metadata ?? undefined;
  return {
    data: result.value,
    contentType: metadata?.contentType || "audio/mpeg",
    metadata,
  };
}

export async function deleteMedia(kv: KVNamespace, key: string): Promise<void> {
  await kv.delete(key);
}
