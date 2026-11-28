interface StoredMedia {
  data: Uint8Array;
  metadata?: Record<string, unknown>;
}

export class InMemoryKVNamespace {
  public readonly store = new Map<string, StoredMedia>();

  async get(key: string, options?: unknown): Promise<unknown> {
    const entry = this.store.get(key);
    if (!entry) return null;
    const type =
      typeof options === "string"
        ? options
        : (options as { type?: string } | undefined)?.type ?? "text";
    if (type === "arrayBuffer") {
      return entry.data.slice().buffer;
    }
    if (type === "json") {
      return JSON.parse(new TextDecoder().decode(entry.data));
    }
    if (type === "stream") {
      return new ReadableStream<Uint8Array>({
        start(controller) {
          controller.enqueue(entry.data);
          controller.close();
        },
      });
    }
    return new TextDecoder().decode(entry.data);
  }

  async getWithMetadata<Metadata = unknown>(
    key: string,
    options?: { type?: "text" | "json" | "arrayBuffer" | "stream" },
  ): Promise<{ value: unknown; metadata: Metadata | null; cacheStatus: string | null }> {
    const entry = this.store.get(key);
    if (!entry) {
      return { value: null, metadata: null, cacheStatus: null };
    }
    const value = await this.get(key, options);
    return {
      value,
      metadata: (entry.metadata as Metadata) ?? null,
      cacheStatus: null,
    };
  }

  async put(
    key: string,
    value: string | ArrayBuffer | ArrayBufferView | ReadableStream,
    options?: { metadata?: Record<string, unknown> },
  ): Promise<void> {
    let bytes: Uint8Array;
    if (typeof value === "string") {
      bytes = new TextEncoder().encode(value);
    } else if (value instanceof ArrayBuffer) {
      bytes = new Uint8Array(value.slice(0));
    } else if (ArrayBuffer.isView(value)) {
      bytes = new Uint8Array(
        value.buffer.slice(value.byteOffset, value.byteOffset + value.byteLength),
      );
    } else {
      bytes = new Uint8Array(await new Response(value).arrayBuffer());
    }
    this.store.set(key, {
      data: bytes,
      metadata: options?.metadata,
    });
  }

  async delete(key: string): Promise<void> {
    this.store.delete(key);
  }

  async list(options?: { prefix?: string }): Promise<{
    keys: Array<{ name: string; metadata?: Record<string, unknown> }>;
    list_complete: boolean;
    cacheStatus: string | null;
  }> {
    const prefix = options?.prefix ?? "";
    const keys = Array.from(this.store.entries())
      .filter(([name]) => name.startsWith(prefix))
      .map(([name, entry]) => ({ name, metadata: entry.metadata }));
    return { keys, list_complete: true, cacheStatus: null };
  }
}

export class MockSendEmail implements SendEmail {
  public sentMessages: Array<EmailMessage | Parameters<SendEmail["send"]>[0]> = [];
  public shouldThrowError: string | null = null;

  async send(message: EmailMessage | Parameters<SendEmail["send"]>[0]): Promise<EmailSendResult> {
    if (this.shouldThrowError) {
      throw new Error(this.shouldThrowError);
    }
    this.sentMessages.push(message);
    return { messageId: `mock-msg-${this.sentMessages.length}` };
  }
}
