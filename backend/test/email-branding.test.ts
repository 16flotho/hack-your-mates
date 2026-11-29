import { describe, expect, it } from "vitest";
import { buildExerciseEmail } from "../src/email";

describe("exercise email branding", () => {
  const params = {
    appBaseUrl: "https://example.com",
    token: "token",
    reportCode: "code",
    scenario: "account-reverification",
  };

  it("uses TUM branding when the group description identifies TUM", () => {
    const email = buildExerciseEmail({ ...params, groupDescription: "Friends at TUM" });
    expect(email.html).toContain("Your TUM IT-Service Team");
  });

  it("uses generic branding when the description does not identify TUM", () => {
    const email = buildExerciseEmail({ ...params, groupDescription: "University friends" });
    expect(email.html).not.toContain("Your TUM IT-Service Team");
  });
});
