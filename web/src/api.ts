export const STATUSES = ['PENDING', 'APPROVED', 'REJECTED'] as const;
export type Status = (typeof STATUSES)[number];

export interface Prescription {
  id: string; member: string; ndc: string; quantity: number; daysSupply: number;
  status: Status; reason: string | null; createdAt: string; updatedAt: string;
}
export interface Page { items: Prescription[]; page: number; size: number; total: number }
export interface Audit { eventId: string; outcome: string; reason: string; correlationId: string; recordedAt: string }
export interface NewPrescription { memberId: string; ndc: string; quantity: number; daysSupply: number }
export type Stats = Record<Status, number>;

export interface Client {
  list(q: string, status: Status | '', page: number): Promise<Page>;
  stats(): Promise<Stats>;
  audit(id: string): Promise<Audit[]>;
  submit(body: NewPrescription, key: string): Promise<void>;
}

/** Talks to the Java services. The token lives in memory only, never in storage. */
export function httpClient(token: () => string): Client {
  async function call(path: string, init: RequestInit = {}) {
    const res = await fetch(path, {
      ...init,
      headers: { Authorization: `Bearer ${token()}`, ...init.headers },
    });
    if (!res.ok) {
      const problem = await res.json().catch(() => null);
      const fallback = res.status === 401 ? 'Paste an access token above. Get one with: python3 scripts/rx.py token'
        : res.status === 403 ? 'Your role cannot do this.' : `Request failed (${res.status}).`;
      throw new Error(problem?.detail ?? fallback);
    }
    return res.json();
  }
  return {
    list: (q, status, page) =>
      call(`/api/v1/prescriptions?${new URLSearchParams({ q, page: String(page), size: '10', ...(status && { status }) })}`),
    stats: () => call('/api/v1/prescriptions/stats'),
    audit: (id) => call(`/api/v1/audit/${encodeURIComponent(id)}`),
    submit: async (body, key) => {
      await call('/api/v1/prescriptions', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', 'Idempotency-Key': key },
        body: JSON.stringify(body),
      });
    },
  };
}
