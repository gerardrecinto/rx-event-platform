import { Audit, Client, NewPrescription, Prescription, Stats } from './api';

/**
 * In-browser stand-in for the Java services, used by the GitHub Pages build.
 * The eligibility rules mirror processor/Rules.java.
 */
export function demoClient(delayMs = 150, seed = 37): Client & { outage: boolean } {
  const formulary = ['00000000001', '00000000002', '00000000003'];
  const rows: Prescription[] = [];
  const keys = new Set<string>();

  const decide = (r: NewPrescription) =>
    r.memberId.endsWith('0') ? 'MEMBER_INACTIVE'
      : !formulary.includes(r.ndc) ? 'NOT_ON_FORMULARY'
      : r.quantity > r.daysSupply * 4 ? 'QUANTITY_LIMIT' : 'ELIGIBLE';

  function add(r: NewPrescription, at: Date, pending = false) {
    const reason = decide(r);
    rows.unshift({
      id: `demo-${rows.length + 1}`, member: `****${r.memberId.slice(-4)}`, ndc: r.ndc,
      quantity: r.quantity, daysSupply: r.daysSupply,
      status: pending ? 'PENDING' : reason === 'ELIGIBLE' ? 'APPROVED' : 'REJECTED',
      reason: pending ? null : reason, createdAt: at.toISOString(), updatedAt: at.toISOString(),
    });
  }

  for (let i = 1; i <= seed; i++) {
    add({
      memberId: `SYN-${String(100000 + i * 7)}`,
      ndc: i % 9 === 0 ? '99999999999' : formulary[i % 3],
      quantity: i % 11 === 0 ? 200 : 30, daysSupply: 30,
    }, new Date(Date.UTC(2026, 0, 1, 8, i)), i % 13 === 0);
  }

  const client = {
    outage: false,
    async run<T>(fn: () => T): Promise<T> {
      await new Promise((done) => setTimeout(done, delayMs));
      if (client.outage) throw new Error('Simulated outage: the service is not reachable.');
      return fn();
    },
    list: (q: string, status: string, page: number) => client.run(() => {
      const term = q.trim().toLowerCase();
      // The server matches member id or NDC prefix; here only the last four digits of a member exist.
      const hits = rows.filter((r) => (!status || r.status === status)
        && (!term || r.ndc.startsWith(term) || r.member.slice(4).startsWith(term)));
      return { items: hits.slice(page * 10, page * 10 + 10), page, size: 10, total: hits.length };
    }),
    stats: () => client.run(() => rows.reduce<Stats>(
      (s, r) => ({ ...s, [r.status]: s[r.status] + 1 }), { PENDING: 0, APPROVED: 0, REJECTED: 0 })),
    audit: (id: string) => client.run<Audit[]>(() => rows
      .filter((r) => r.id === id && r.status !== 'PENDING')
      .map((r) => ({ eventId: `evt-${r.id}`, outcome: r.status, reason: r.reason!,
        correlationId: `corr-${r.id}`, recordedAt: r.updatedAt }))),
    submit: (body: NewPrescription, key: string) => client.run(() => {
      if (!keys.has(key)) add(body, new Date());
      keys.add(key);
    }),
  };
  return client;
}
