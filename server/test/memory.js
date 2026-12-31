export function memoryStore() {
  const sessions = new Map()
  const backups = new Map()
  const accounts = new Map()
  const attempts = new Map()
  return {
    sessions, backups, accounts,
    async addAccount(a) {
      if (accounts.has(a.email)) return false
      accounts.set(a.email, { ...a })
      return true
    },
    async findAccount(email) { return accounts.get(email) },
    async setPassword(user, password) {
      for (const a of accounts.values()) if (a.user === user) a.password = password
    },
    async countAttempt(key) {
      attempts.set(key, (attempts.get(key) ?? 0) + 1)
      return attempts.get(key)
    },
    async removeOtherSessions(user, keep) {
      for (const [key, s] of sessions) if (s.user === user && key !== keep) sessions.delete(key)
    },
    async addSession(s) { sessions.set(s.key, s) },
    async findSession(key) { return sessions.get(key) },
    async removeSession(key) { sessions.delete(key) },
    async getBackup(user) { return backups.get(user) },
    async putBackup(user, doc, base) {
      if ((backups.get(user)?.version ?? 0) !== base) return false
      backups.set(user, { doc, version: base + 1 })
      return true
    },
    async eraseUser(user) {
      backups.delete(user)
      for (const [email, a] of accounts) if (a.user === user) accounts.delete(email)
      for (const [key, s] of sessions) if (s.user === user) sessions.delete(key)
    },
  }
}
