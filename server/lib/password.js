import { randomBytes, scrypt, timingSafeEqual } from 'node:crypto'
import { promisify } from 'node:util'

const derive = promisify(scrypt)
const COST = { N: 2 ** 15, r: 8, p: 3, maxmem: 64 * 1024 * 1024 }

/** Slow on purpose, so a stolen database does not give up its passwords. */
export async function hashPassword(password) {
  const salt = randomBytes(16)
  const key = await derive(password.normalize('NFKC'), salt, 32, COST)
  return `${salt.toString('base64url')}.${key.toString('base64url')}`
}

// Checked when the email is unknown, so the answer takes equally long either way.
const nobody = hashPassword(randomBytes(16).toString('hex'))

export async function checkPassword(password, stored) {
  const [salt, key] = (stored ?? (await nobody)).split('.').map((part) => Buffer.from(part, 'base64url'))
  const same = timingSafeEqual(key, await derive(password.normalize('NFKC'), salt, 32, COST))
  return same && stored != null
}
