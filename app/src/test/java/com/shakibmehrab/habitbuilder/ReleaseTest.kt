package com.shakibmehrab.habitbuilder

import com.shakibmehrab.habitbuilder.update.releaseFromJson
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class ReleaseTest {
    private val abc = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
    private fun json(size: Int, sha: String) =
        """{"code":7,"name":"1.2.0","notes":"New","apk":"https://x/a.apk","size":$size,"sha256":"$sha"}"""

    @Test fun onlyTheExactFileIsAccepted() {
        val file = File.createTempFile("update", ".apk").apply { writeText("abc"); deleteOnExit() }
        assertEquals(7, releaseFromJson(json(3, abc)).code)
        assertTrue(releaseFromJson(json(3, abc)).matches(file))
        assertTrue(releaseFromJson(json(3, abc.uppercase())).matches(file))
        assertFalse(releaseFromJson(json(4, abc)).matches(file))
        assertFalse(releaseFromJson(json(3, abc.replace('b', 'c'))).matches(file))
    }
}
