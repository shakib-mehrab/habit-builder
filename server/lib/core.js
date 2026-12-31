// All rules of the backup service. No Google, MongoDB or Vercel in here, so it can be tested alone.
import { createHash, randomBytes } from 'node:crypto'

const MAX_BYTES = 1_000_000
const SESSION_DAYS = 180

const json = (status, body) => Response.json(body, { status, headers: { 'Cache-Control': 'no-store' } })
const problem = (status, error) => json(status, { error })
const hash = (token) => createHash('sha256').update(token).digest('hex')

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

/**
 * @param store   sessions and backups, see mongo.js
 * @param verify  turns a Google ID token into the account's stable id, or throws
 */
export function createCore({ store, verify, now = () => Date.now() }) {
  // Only a hash is stored, so a leaked database cannot be used to sign in.
  async function account(request) {
    const token = /^Bearer ([\w-]{20,})$/.exec(request.headers.get('authorization') ?? '')?.[1]
    if (!token) return null
    const session = await store.findSession(hash(token))
    return session && session.expires > now() ? { user: session.user, key: hash(token) } : null
  }

  return {
    async signIn(request) {
      const { value } = await readJson(request)
      if (typeof value?.idToken !== 'string') return problem(400, 'missing_token')
      let user
      try {
        user = await verify(value.idToken)
      } catch {
        return problem(401, 'google_rejected')
      }
      const token = randomBytes(32).toString('base64url')
      await store.addSession({ key: hash(token), user, expires: now() + SESSION_DAYS * 86_400_000 })
      return json(200, { token })
    },

    async signOut(request) {
      const me = await account(request)
      if (me) await store.removeSession(me.key)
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

    /** Removes everything held about the account. */
    async erase(request) {
      const me = await account(request)
      if (!me) return problem(401, 'signed_out')
      await store.eraseUser(me.user)
      return json(200, {})
    },
  }
}
