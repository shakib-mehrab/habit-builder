// The real rules with an in-memory store, for trying the app without a database.
import { createServer } from 'node:http'
import { createCore } from '../lib/core.js'
import { memoryStore } from './memory.js'

const core = createCore({ store: memoryStore() })
const routes = {
  'POST /api/session': core.signIn, 'DELETE /api/session': core.signOut,
  'GET /api/backup': core.load, 'PUT /api/backup': core.save,
  'POST /api/account': core.signUp, 'PUT /api/account': core.changePassword, 'DELETE /api/account': core.erase,
}
createServer(async (req, res) => {
  const chunks = []
  for await (const chunk of req) chunks.push(chunk)
  const handler = routes[`${req.method} ${req.url}`]
  const body = chunks.length ? Buffer.concat(chunks) : undefined
  const answer = handler
    ? await handler(new Request('http://localhost' + req.url, { method: req.method, headers: req.headers, body }))
    : new Response('{}', { status: 404 })
  console.log(req.method, req.url, answer.status)
  res.writeHead(answer.status, { 'content-type': 'application/json' }).end(await answer.text())
}).listen(8787, '127.0.0.1', () => console.log('fake server on 8787'))
