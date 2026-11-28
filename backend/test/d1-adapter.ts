import { DatabaseSync, type SQLInputValue } from "node:sqlite";

type BoundParam = SQLInputValue;

function toSqlValue(value: unknown): BoundParam {
  if (value === undefined || value === null) return null;
  if (typeof value === "string" || typeof value === "number" || typeof value === "bigint") {
    return value;
  }
  if (typeof value === "boolean") {
    return value ? 1 : 0;
  }
  if (value instanceof Uint8Array) {
    return value;
  }
  if (value instanceof ArrayBuffer) {
    return new Uint8Array(value);
  }
  return String(value);
}

class SqlitePreparedStatement implements D1PreparedStatement {
  private readonly db: DatabaseSync;
  private readonly sql: string;
  private readonly params: BoundParam[];

  constructor(db: DatabaseSync, sql: string, params: BoundParam[] = []) {
    this.db = db;
    this.sql = sql;
    this.params = params;
  }

  bind(...values: unknown[]): D1PreparedStatement {
    return new SqlitePreparedStatement(
      this.db,
      this.sql,
      values.map((v) => toSqlValue(v)),
    );
  }

  async first<T = unknown>(colName?: string): Promise<T | null> {
    const stmt = this.db.prepare(this.sql);
    const row = stmt.get(...this.params) as Record<string, unknown> | undefined;
    if (!row) return null;
    if (colName !== undefined) {
      return (row[colName] as T) ?? null;
    }
    return row as T;
  }

  async run<T = Record<string, unknown>>(): Promise<D1Result<T>> {
    const stmt = this.db.prepare(this.sql);
    const res = stmt.run(...this.params);
    return {
      results: [],
      success: true,
      meta: {
        duration: 0,
        size_after: 0,
        rows_read: 0,
        rows_written: Number(res.changes ?? 0),
        last_row_id: Number(res.lastInsertRowid ?? 0),
        changed_db: Number(res.changes ?? 0) > 0,
        changes: Number(res.changes ?? 0),
      },
    } as unknown as D1Result<T>;
  }

  async all<T = Record<string, unknown>>(): Promise<D1Result<T>> {
    const stmt = this.db.prepare(this.sql);
    const rows = stmt.all(...this.params) as T[];
    return {
      results: rows,
      success: true,
      meta: {
        duration: 0,
        size_after: 0,
        rows_read: rows.length,
        rows_written: 0,
        last_row_id: 0,
        changed_db: false,
        changes: 0,
      },
    } as unknown as D1Result<T>;
  }

  raw<T = unknown[]>(options: { columnNames: true }): Promise<[string[], ...T[]]>;
  raw<T = unknown[]>(options?: { columnNames?: false }): Promise<T[]>;
  async raw<T = unknown[]>(
    options?: { columnNames?: boolean },
  ): Promise<T[] | [string[], ...T[]]> {
    const stmt = this.db.prepare(this.sql);
    const rows = stmt.all(...this.params) as Record<string, unknown>[];
    if (rows.length === 0) {
      return options?.columnNames ? ([[]] as unknown as [string[], ...T[]]) : [];
    }
    const cols = Object.keys(rows[0]!);
    const values = rows.map((r) => cols.map((c) => r[c])) as T[];
    if (options?.columnNames) {
      return [cols, ...values];
    }
    return values;
  }
}

export class NodeSqliteD1Database implements D1Database {
  public readonly sqlite: DatabaseSync;

  constructor(migrationSql?: string) {
    this.sqlite = new DatabaseSync(":memory:");
    if (migrationSql) {
      this.sqlite.exec(migrationSql);
    }
  }

  prepare(query: string): D1PreparedStatement {
    return new SqlitePreparedStatement(this.sqlite, query);
  }

  async batch<T = unknown>(statements: D1PreparedStatement[]): Promise<D1Result<T>[]> {
    const results: D1Result<T>[] = [];
    this.sqlite.exec("BEGIN");
    try {
      for (const stmt of statements) {
        results.push(await stmt.run<T>());
      }
      this.sqlite.exec("COMMIT");
    } catch (err) {
      this.sqlite.exec("ROLLBACK");
      throw err;
    }
    return results;
  }

  async exec(query: string): Promise<D1ExecResult> {
    this.sqlite.exec(query);
    return { count: 1, duration: 0 };
  }

  withSession(_constraintOrBookmark?: string): D1DatabaseSession {
    throw new Error("D1DatabaseSession is not implemented in test double");
  }

  async dump(): Promise<ArrayBuffer> {
    throw new Error("dump() is not implemented in test double");
  }
}
