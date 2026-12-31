// All rules of the backup service. No MongoDB or Vercel in here, so it can be tested alone.
import { createHash, randomBytes, randomUUID } from 'node:crypto'
import { checkPassword, hashPassword } from './password.js'

const MAX_BYTES = 1_000_000
const SESSION_DAYS = 180
const MINUTE = 60_000

const json = (status, body) => Response.json(body, { status, headers: { 'Cache-Control': 'no-store' } })
const problem = (status, error) => json(status, { error })
const hash = (text) => createHash('sha256').update(text).digest('hex')

async function readJson(request) {
  const text = await request.text()
  if (Buffer.byteLength(text) > MAX_BYTES) return { tooBig: true }
  try {
    const value = JSON.parse(text)
    return value && typeof value === 'object' ? { value } : {}
  } catch {
    return {}
  }
}

function cleanEmail(value) {
  const email = typeof value === 'string' ? value.trim().toLowerCase() : ''
  return email.length <= 254 && /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email) ? email : null
}

const goodPassword = (value) => typeof value === 'string' && value.length >= 8 && value.length <= 200

/** @param store  accounts, sessions, backups and attempt counters, see mongo.js */
export function createCore({ store, now = () => Date.now() }) {
  // Only a hash is stored, so a leaked database cannot be used to sign in.
  async function account(request) {
    const token = /^Bearer ([\w-]{20,})$/.exec(request.headers.get('authorization') ?? '')?.[1]
    if (!token) return null
    const session = await store.findSession(hash(token))
    return session && session.expires > now() ? { user: session.user, key: hash(token) } : null
  }

  async function openSession(user) {
    const token = randomBytes(32).toString('base64url')
    await store.addSession({ key: hash(token), user, expires: now() + SESSION_DAYS * 86_400_000 })
    return json(200, { token })
  }

  /** True once `what` has been tried more than `limit` times in the current stretch of time. */
  async function tooMany(what, limit, minutes) {
    const stretch = Math.floor(now() / (minutes * MINUTE))
    const count = await store.countAttempt(hash(`${what}|${stretch}`), (stretch + 1) * minutes * MINUTE)
    return count > limit
  }

  // Vercel sets this header itself; a caller cannot choose it.
  const address = (request) => request.headers.get('x-real-ip') ?? 'unknown'

  return {
    async signUp(request) {
      const { value } = await readJson(request)
      const email = cleanEmail(value?.email)
      if (!email || !goodPassword(value.password)) return problem(400, 'bad_request')
      if (await tooMany(`up|${address(request)}`, 10, 60)) return problem(429, 'slow_down')
      const user = randomUUID()
      const added = await store.addAccount({ email, user, password: await hashPassword(value.password) })
      return added ? openSession(user) : problem(409, 'email_taken')
    },

    async signIn(request) {
      const { value } = await readJson(request)
      const email = cleanEmail(value?.email)
      if (!email || typeof value.password !== 'string' || value.password.length > 200) return problem(401, 'wrong_login')
      const ip = address(request)
      const limits = await Promise.all([
        tooMany(`in|${ip}`, 30, 15), tooMany(`in|${ip}|${email}`, 8, 15), tooMany(`in||${email}`, 50, 15),
      ])
      if (limits.includes(true)) return problem(429, 'slow_down')
      const found = await store.findAccount(email)
      if (!(await checkPassword(value.password, found?.password))) return problem(401, 'wrong_login')
      return openSession(found.user)
    },

    async signOut(request) {
      const me = await account(request)
      if (me) await store.removeSession(me.key)
      return json(200, {})
    },

    /** Works from any signed-in phone, which is the way back in after a forgotten password. */
    async changePassword(request) {
      const me = await account(request)
      if (!me) return problem(401, 'signed_out')
      const { value } = await readJson(request)
      if (!goodPassword(value?.password)) return problem(400, 'bad_request')
      await store.setPassword(me.user, await hashPassword(value.password))
      await store.removeOtherSessions(me.user, me.key)
      return json(200, {})
    },

    async load(request) {
      const me = await account(request)
      if (!me) return problem(401, 'signed_out')
      const backup = await store.getBackup(me.user)
      return backup ? json(200, { doc: backup.doc, version: backup.version }) : problem(404, 'no_backup')
    },

    /** `base` is the version the phone last saw. If another phone saved since, nothing is overwritten. */
    async save(request) {
      const me = await account(request)
      if (!me) return problem(401, 'signed_out')
      const { value, tooBig } = await readJson(request)
      if (tooBig) return problem(413, 'too_big')
      if (typeof value?.doc !== 'string' || !Number.isInteger(value.base)) return problem(400, 'bad_request')
      const saved = await store.putBackup(me.user, value.doc, value.base, now())
      return saved ? json(200, { version: value.base + 1 }) : problem(409, 'changed_elsewhere')
    },

    /** Removes everything held about the account, and the account itself. */
    async erase(request) {
      const me = await account(request)
      if (!me) return problem(401, 'signed_out')
      await store.eraseUser(me.user)
      return json(200, {})
    },
  }
}
