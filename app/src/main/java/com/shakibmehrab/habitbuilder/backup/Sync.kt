package com.shakibmehrab.habitbuilder.backup

import java.io.IOException

/** What has to be remembered between runs. */
interface Memory {
    var token: String?
    var email: String?
    /** Version of the cloud copy this phone last matched. */
    var seen: Int
    var dirty: Boolean
    /** Another phone changed the cloud copy, and the user has to choose. */
    var clash: Boolean
}

/** The habits on this phone. */
interface Local {
    fun isEmpty(): Boolean
    fun export(): String
    fun replace(doc: String)
}

/** Decides what moves where. Calls block. Nothing is ever overwritten without either side having seen it. */
class Sync(private val cloud: Cloud, private val memory: Memory, private val local: Local) {

    @Synchronized
    fun signIn(email: String, password: String, new: Boolean) {
        val token = if (new) cloud.signUp(email, password) else cloud.signIn(email, password)
        memory.token = token
        memory.email = email
        memory.seen = 0
        memory.clash = false
        memory.dirty = true
        val remote = cloud.load(token)
        when {
            remote == null -> push()
            local.isEmpty() -> adopt(remote)
            remote.doc == local.export() -> matched(remote.version)
            else -> memory.clash = true
        }
    }

    /** Sends local changes, if any. */
    @Synchronized
    fun push() {
        val token = memory.token ?: return
        if (!memory.dirty || memory.clash) return
        guarded {
            memory.dirty = false
            try {
                memory.seen = cloud.save(token, local.export(), memory.seen)
            } catch (e: IOException) {
                memory.dirty = true
                throw e
            }
        }
    }

    @Synchronized
    fun keepPhone() {
        val token = memory.token ?: return
        guarded {
            memory.seen = cloud.load(token)?.version ?: 0
            memory.clash = false
            memory.dirty = true
        }
        push()
    }

    @Synchronized
    fun keepCloud() {
        val token = memory.token ?: return
        guarded { cloud.load(token)?.let(::adopt) }
    }

    @Synchronized
    fun signOut() {
        val token = memory.token ?: return
        forget()
        try {
            cloud.signOut(token)
        } catch (_: IOException) {
            // Offline: the session simply runs out on the server.
        }
    }

    @Synchronized
    fun changePassword(password: String) {
        val token = memory.token ?: return
        guarded { cloud.changePassword(token, password) }
    }

    /** Deletes the account and its copy. The habits on the phone stay. */
    @Synchronized
    fun erase() {
        val token = memory.token ?: return
        guarded { cloud.erase(token) }
        forget()
    }

    private fun adopt(remote: Cloud.Backup) {
        local.replace(remote.doc)
        matched(remote.version)
    }

    private fun matched(version: Int) {
        memory.seen = version
        memory.dirty = false
        memory.clash = false
    }

    private fun forget() {
        memory.token = null
        memory.email = null
        memory.seen = 0
        memory.dirty = false
        memory.clash = false
    }

    private fun guarded(work: () -> Unit) = try {
        work()
    } catch (e: Cloud.SignedOut) {
        forget()
        throw e
    } catch (e: Cloud.ChangedElsewhere) {
        memory.clash = true
        throw e
    }
}
