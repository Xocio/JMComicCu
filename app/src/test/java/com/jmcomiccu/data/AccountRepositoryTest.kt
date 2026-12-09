package com.jmcomiccu.data

import com.jmcomiccu.comic.Outcome
import com.jmcomiccu.comic.UserAccount
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountRepositoryTest {
    private class FakeSource : StubAccountSource() {
        var loggedOut = false
        var lastPassword: String? = null

        var logins = 0

        override suspend fun login(username: String, password: String): Outcome<UserAccount> {
            logins++
            lastPassword = password
            return if (password == "bad") Outcome.Err("wrong") else Outcome.Ok(UserAccount(id = "7", username = username, favoriteCount = 2))
        }

        override fun logout() {
            loggedOut = true
        }
    }

    @Test
    fun successfulLoginIsStoredWithoutThePassword() = runBlocking {
        val store = MemoryTextStore()
        val repository = AccountRepository(FakeSource(), store)

        val outcome = repository.login(" alice ", "secret")

        assertTrue(outcome is Outcome.Ok)
        assertEquals("alice", repository.account.value?.username)
        assertFalse(store.read().orEmpty().contains("secret"))
        assertEquals("alice", AccountRepository(FakeSource(), store).account.value?.username)
    }

    @Test
    fun failedLoginKeepsTheSignedOutState() = runBlocking {
        val repository = AccountRepository(FakeSource(), MemoryTextStore())

        assertTrue(repository.login("alice", "bad") is Outcome.Err)
        assertNull(repository.account.value)
    }

    @Test
    fun logoutClearsTheStoredAccount() = runBlocking {
        val source = FakeSource()
        val store = MemoryTextStore()
        val repository = AccountRepository(source, store)
        repository.login("alice", "secret")
        repository.update { it.copy(favoriteCount = 3) }
        assertEquals(3, repository.account.value?.favoriteCount)

        repository.logout()

        assertTrue(source.loggedOut)
        assertNull(repository.account.value)
        assertNull(store.read())
    }

    @Test
    fun refreshSignsInAgainWithSavedCredentials() = runBlocking {
        val source = FakeSource()
        val vault = MemoryCredentialVault()
        var now = 1_000L
        val repository = AccountRepository(source, MemoryTextStore(), vault, clock = { now })
        repository.login("alice", "secret")
        assertEquals(Credentials("alice", "secret"), vault.read())

        now += 60_000L
        assertTrue(repository.refreshSession())
        assertEquals(2, source.logins)
        assertEquals("secret", source.lastPassword)

        assertTrue(repository.refreshSession())
        assertEquals(2, source.logins)
    }

    @Test
    fun refreshFailsWithoutCredentialsOrAccount() = runBlocking {
        val source = FakeSource()
        val signedIn = AccountRepository(source, MemoryTextStore("{\"id\":\"7\",\"username\":\"alice\"}"))
        assertFalse(signedIn.refreshSession())

        val vault = MemoryCredentialVault()
        val repository = AccountRepository(source, MemoryTextStore(), vault)
        repository.login("alice", "secret")
        repository.logout()
        assertNull(vault.read())
        assertFalse(repository.refreshSession())
        assertEquals(1, source.logins)
    }

    @Test
    fun failedRefreshKeepsTheAccount() = runBlocking {
        val source = FakeSource()
        var now = 0L
        val vault = MemoryCredentialVault()
        val repository = AccountRepository(source, MemoryTextStore(), vault, clock = { now })
        repository.login("alice", "secret")
        vault.save(Credentials("alice", "bad"))
        now = 100_000L

        assertFalse(repository.refreshSession())
        assertEquals("alice", repository.account.value?.username)
    }
}
