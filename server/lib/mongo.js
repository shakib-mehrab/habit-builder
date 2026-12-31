import { MongoClient } from 'mongodb'

let ready

// One connection is shared by all requests a warm function serves.
function database() {
  ready ??= (async () => {
    const client = await new MongoClient(process.env.MONGODB_URI.trim(), { maxPoolSize: 5 }).connect()
    const db = client.db('habit_builder')
    await db.collection('sessions').createIndex({ expiresAt: 1 }, { expireAfterSeconds: 0 })
    await db.collection('sessions').createIndex({ user: 1 })
    await db.collection('accounts').createIndex({ user: 1 })
    await db.collection('attempts').createIndex({ expiresAt: 1 }, { expireAfterSeconds: 0 })
    return db
  })().catch((error) => {
    ready = undefined
    throw error
  })
  return ready
}

/** Inserts, or returns false if that _id is already there. */
async function insertNew(collection, doc) {
  try {
    await collection.insertOne(doc)
    return true
  } catch (error) {
    if (error.code === 11000) return false
    throw error
  }
}

export const mongoStore = {
  // The email is the _id, so two people can never hold the same one.
  async addAccount({ email, user, password }) {
    return insertNew((await database()).collection('accounts'), { _id: email, user, password })
  },
  async findAccount(email) {
    return (await database()).collection('accounts').findOne({ _id: email })
  },
  async setPassword(user, password) {
    await (await database()).collection('accounts').updateOne({ user }, { $set: { password } })
  },
  async countAttempt(key, expires) {
    const doc = await (await database()).collection('attempts').findOneAndUpdate(
      { _id: key }, { $inc: { count: 1 }, $setOnInsert: { expiresAt: new Date(expires) } },
      { upsert: true, returnDocument: 'after' },
    )
    return doc.count
  },
  async removeOtherSessions(user, key) {
    await (await database()).collection('sessions').deleteMany({ user, _id: { $ne: key } })
  },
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
    if (base === 0) return insertNew(backups, { _id: user, ...fields })
    const result = await backups.updateOne({ _id: user, version: base }, { $set: fields })
    return result.matchedCount === 1
  },
  async eraseUser(user) {
    const db = await database()
    await db.collection('backups').deleteOne({ _id: user })
    await db.collection('sessions').deleteMany({ user })
    await db.collection('accounts').deleteOne({ user })
  },
}
