import { MongoClient } from 'mongodb'

let ready

// One connection is shared by all requests a warm function serves.
function database() {
  ready ??= (async () => {
    const client = await new MongoClient(process.env.MONGODB_URI, { maxPoolSize: 5 }).connect()
    const db = client.db('habit_builder')
    await db.collection('sessions').createIndex({ expiresAt: 1 }, { expireAfterSeconds: 0 })
    await db.collection('sessions').createIndex({ user: 1 })
    return db
  })().catch((error) => {
    ready = undefined
    throw error
  })
  return ready
}

export const mongoStore = {
  async addSession({ key, user, expires }) {
    const db = await database()
    await db.collection('sessions').insertOne({ _id: key, user, expiresAt: new Date(expires) })
  },
  async findSession(key) {
    const db = await database()
    const found = await db.collection('sessions').findOne({ _id: key })
    return found && { user: found.user, expires: found.expiresAt.getTime() }
  },
  async removeSession(key) {
    const db = await database()
    await db.collection('sessions').deleteOne({ _id: key })
  },
  async getBackup(user) {
    const db = await database()
    return db.collection('backups').findOne({ _id: user })
  },
  async putBackup(user, doc, base, at) {
    const backups = (await database()).collection('backups')
    const fields = { doc, version: base + 1, savedAt: new Date(at) }
    if (base === 0) {
      try {
        await backups.insertOne({ _id: user, ...fields })
        return true
      } catch (error) {
        if (error.code === 11000) return false
        throw error
      }
    }
    const result = await backups.updateOne({ _id: user, version: base }, { $set: fields })
    return result.matchedCount === 1
  },
  async eraseUser(user) {
    const db = await database()
    await db.collection('backups').deleteOne({ _id: user })
    await db.collection('sessions').deleteMany({ user })
  },
}
