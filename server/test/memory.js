export function memoryStore() {
  const sessions = new Map()
  const backups = new Map()
  return {
    sessions, backups,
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
      for (const [key, s] of sessions) if (s.user === user) sessions.delete(key)
    },
  }
}

export const fakeVerify = async (token) => {
  if (!token.startsWith('fake:')) throw new Error('bad token')
  return token.slice(5)
}
