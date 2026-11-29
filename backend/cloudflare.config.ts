import { bindings, defineConfig, triggers } from "cf/config";

export default defineConfig({
	worker: {
		name: "hackyourmates-backend",
		compatibilityDate: "2025-11-01",
		entrypoint: "src/index.ts",
		// Advances video calls whose render is still in flight, so they ring even
		// when neither phone has the app open.
		triggers: [triggers.scheduled({ schedule: "* * * * *" })],
		domains: [
			"fish.unexcellent.com",
		],
		env: {
			APP_BASE_URL: bindings.text("https://fish.unexcellent.com"),
			EMAIL_FROM_ADDRESS: bindings.text("it-support@fish.unexcellent.com"),
			EMAIL_FROM_NAME: bindings.text("IT Services"),
			LLM_API_URL: bindings.text("https://llm.hackatum.check24.de/api/v1/proxy/anthropic/auto/v1/messages"),
			LLM_MODEL: bindings.text("claude-haiku-5-5"),
			DEEPSEEK_EMAIL_MODEL: bindings.text("deepseek-flash"),
			DEMO_MODE: bindings.text("1"),
			ANAM_DELIVERY_MODE: bindings.text("realtime"),
			DB: bindings.d1({
				name: "hackyourmates-db",
				id: "4bdcf02a-f7e1-4a5f-bd4d-9ff1c7ca93d2",
			}),
			MEDIA_KV: bindings.kv({
				id: "9da3a6600d0241db976a7fed9148400b",
			}),
			EMAIL: bindings.sendEmail({}),
		},
	},
});
