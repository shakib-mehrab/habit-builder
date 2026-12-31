import assert from 'node:assert/strict'
import { test } from 'node:test'
import { createCore } from '../lib/core.js'
import { memoryStore } from './memory.js'

function setup() {
  let time = 1_000
  const store = memoryStore()
  const core = createCore({ store, now: () => time })
  const request = (method, body, token) => new Request('http://x/', {
    method, body: body && JSON.stringify(body), headers: token ? { authorization: `Bearer ${token}` } : {},
  })
  const login = (user, password = 'a good password') => core.signIn(request('POST', { email: `${user}@x.co`, password }))
  const signIn = async (user) => {
    await core.signUp(request('POST', { email: `${user}@x.co`, password: 'a good password' }))
    return (await (await login(user)).json()).token
  }
  return { store, core, request, signIn, login, wait: (ms) => { time += ms } }
}

test('sign up checks the email and password, and an email works once', async () => {
  const { store, core, request, login } = setup()
  const up = async (email, password) => (await core.signUp(request('POST', { email, password }))).status
  assert.equal(await up('nope', 'a good password'), 400)
  assert.equal(await up('a@x.co', 'short'), 400)
  assert.equal(await up(' A@X.co ', 'a good password'), 200)
  assert.equal(await up('a@x.co', 'another password'), 409)
  assert.equal((await login('a')).status, 200)
  assert.ok(!JSON.stringify([...store.accounts.values()]).includes('a good password'))
})

test('a wrong password and an unknown email look the same', async () => {
  const { signIn, login, core, request } = setup()
  await signIn('a')
  const [wrong, unknown] = [await login('a', 'not the password'), await login('b')]
  assert.deepEqual([wrong.status, await wrong.json()], [unknown.status, await unknown.json()])
  assert.equal(wrong.status, 401)
  for (const body of [{}, { email: 'a@x.co' }, { email: { $ne: null }, password: { $ne: null } }])
    assert.equal((await core.signIn(request('POST', body))).status, 401)
})

test('guessing is stopped, then allowed again later', async () => {
  const { signIn, login, wait } = setup()
  await signIn('a')
  for (let i = 0; i < 7; i++) assert.equal((await login('a', 'guess number ' + i)).status, 401)
  assert.equal((await login('a')).status, 429)
  wait(15 * 60_000)
  assert.equal((await login('a')).status, 200)
})

test('a new password ends the other sessions and the old password', async () => {
  const { core, request, signIn, login } = setup()
  const [mine, other] = [await signIn('a'), await signIn('a')]
  assert.equal((await core.changePassword(request('PUT', { password: 'brand new one' }))).status, 401)
  assert.equal((await core.changePassword(request('PUT', { password: 'short' }, mine))).status, 400)
  assert.equal((await core.changePassword(request('PUT', { password: 'brand new one' }, mine))).status, 200)
  assert.equal((await core.load(request('GET', undefined, mine))).status, 404)
  assert.equal((await core.load(request('GET', undefined, other))).status, 401)
  assert.equal((await login('a')).status, 401)
  assert.equal((await login('a', 'brand new one')).status, 200)
})

test('nothing works without a session', async () => {
  const { core, request } = setup()
  for (const [method, run] of [['GET', core.load], ['PUT', core.save], ['DELETE', core.erase]]) {
    assert.equal((await run(request(method))).status, 401)
    assert.equal((await run(request(method, undefined, 'x'.repeat(43)))).status, 401)
  }
})

test('save, load and save again', async () => {
  const { core, request, signIn } = setup()
  const token = await signIn('a')
  assert.equal((await core.load(request('GET', undefined, token))).status, 404)
  assert.deepEqual(await (await core.save(request('PUT', { doc: 'one', base: 0 }, token))).json(), { version: 1 })
  assert.equal((await core.save(request('PUT', { doc: 'two', base: 1 }, token))).status, 200)
  assert.deepEqual(await (await core.load(request('GET', undefined, token))).json(), { doc: 'two', version: 2 })
})

test('an older phone cannot overwrite a newer backup', async () => {
  const { core, request, signIn } = setup()
  const [one, two] = [await signIn('a'), await signIn('a')]
  await core.save(request('PUT', { doc: 'first', base: 0 }, one))
  assert.equal((await core.save(request('PUT', { doc: 'other', base: 0 }, two))).status, 409)
  assert.equal((await (await core.load(request('GET', undefined, two))).json()).doc, 'first')
})

test('accounts never see each other', async () => {
  const { core, request, signIn } = setup()
  const [a, b] = [await signIn('a'), await signIn('b')]
  await core.save(request('PUT', { doc: 'private', base: 0 }, a))
  assert.equal((await core.load(request('GET', undefined, b))).status, 404)
  await core.erase(request('DELETE', undefined, b))
  assert.equal((await core.load(request('GET', undefined, a))).status, 200)
})

test('erase removes the backup and every session', async () => {
  const { store, core, request, signIn } = setup()
  const [one, two] = [await signIn('a'), await signIn('a')]
  await core.save(request('PUT', { doc: 'x', base: 0 }, one))
  await core.erase(request('DELETE', undefined, one))
  assert.equal(store.backups.size + store.sessions.size + store.accounts.size, 0)
  assert.equal((await core.load(request('GET', undefined, two))).status, 401)
})

test('sessions end on sign out and after 180 days, and are stored hashed', async () => {
  const { store, core, request, signIn, wait } = setup()
  const one = await signIn('a')
  assert.ok(![...store.sessions.keys()].includes(one))
  await core.signOut(request('DELETE', undefined, one))
  assert.equal((await core.load(request('GET', undefined, one))).status, 401)
  const two = await signIn('a')
  wait(181 * 86_400_000)
  assert.equal((await core.load(request('GET', undefined, two))).status, 401)
})

test('bad and oversized saves are refused', async () => {
  const { core, request, signIn } = setup()
  const token = await signIn('a')
  assert.equal((await core.save(request('PUT', { doc: 5, base: 0 }, token))).status, 400)
  assert.equal((await core.save(request('PUT', { doc: 'x' }, token))).status, 400)
  assert.equal((await core.save(request('PUT', { doc: 'x'.repeat(1_000_001), base: 0 }, token))).status, 413)
})
