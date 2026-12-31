import { OAuth2Client } from 'google-auth-library'
import { createCore } from './core.js'
import { mongoStore } from './mongo.js'

const google = new OAuth2Client()

async function verify(idToken) {
  const audience = process.env.GOOGLE_CLIENT_ID
  if (!audience) throw new Error('GOOGLE_CLIENT_ID is not set')
  const ticket = await google.verifyIdToken({ idToken, audience })
  return ticket.getPayload().sub
}

export const core = createCore({ store: mongoStore, verify })
