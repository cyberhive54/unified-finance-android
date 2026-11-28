package com.ezfinance.app.data.repository

import com.ezfinance.app.data.model.ActivityInsert
import com.ezfinance.app.data.model.ContactInput
import com.ezfinance.app.data.model.ContactInsert
import com.ezfinance.app.data.model.ContactRow
import com.ezfinance.app.data.model.ContactUpdate
import com.ezfinance.app.data.model.TransactionRow
import com.ezfinance.app.ui.feature.contacts.ContactSort
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val TODAY = "2026-11-28"
private const val NOW = "2026-11-28T10:00:00Z"

private fun contact(
    id: String,
    name: String,
    phone: String? = null,
    email: String? = null,
    created: String = "2026-11-01T00:00:00Z",
) = ContactRow(id = id, userId = "user-1", name = name, phone = phone, email = email, createdAt = created)

private fun entry(id: String, contactId: String, amount: Double, direction: String, date: String) = TransactionRow(
    id = id,
    userId = "user-1",
    amount = amount,
    direction = direction,
    source = "ledger",
    contactId = contactId,
    currency = "USD",
    date = date,
)

private class FakeContactsSource(
    private var contacts: MutableList<ContactRow> = mutableListOf(),
    private val entries: List<TransactionRow> = emptyList(),
    private val activities: MutableList<ActivityInsert> = mutableListOf(),
) : ContactsDataSource {
    val hardDeletes = mutableListOf<String>()

    override suspend fun listContacts(userId: String) = contacts.toList()
    override suspend fun listEntries(userId: String) = entries
    override suspend fun listActivities(userId: String) = activities.toList()
    override suspend fun insertContact(row: ContactInsert): ContactRow {
        val created = contact("new-contact", row.name, row.phone, row.email)
        contacts.add(created)
        return created
    }
    override suspend fun updateContact(userId: String, id: String, row: ContactUpdate): ContactRow {
        val index = contacts.indexOfFirst { it.id == id }.also { check(it >= 0) }
        contacts[index] = contacts[index].copy(
            name = row.name, phone = row.phone, email = row.email,
            address = row.address, notes = row.notes, photoUrl = row.photoUrl,
        )
        return contacts[index]
    }
    override suspend fun hardDelete(userId: String, id: String) {
        hardDeletes.add(id)
        contacts.removeAll { it.id == id }
    }
    override suspend fun insertActivity(row: ActivityInsert): ActivityInsert {
        activities.add(0, row)
        return row
    }
}

class ContactsRepositoryTest {

    @Test
    fun `prefix outranks substring with the canonical weights`() {
        assertEquals(1092, scoreContact("Ranjheya", null, null, "ranj"))
        assertEquals(490, scoreContact("Nobody", "9876543210", null, "987"))
        assertEquals(499, scoreContact("Ranjheya", null, null, "anj"))
        assertEquals(0, scoreContact("Ranjheya", null, null, "zzz"))
        val ranked = smartSearchContacts(
            listOf(contact("n", "Ranjheya"), contact("p", "Nobody", phone = "9876543210")),
            "ranj",
        )
        assertEquals("n", ranked.first().contact.id)
    }

    @Test
    fun `all nine sorts apply the locked tie breaks`() {
        val rows = listOf(
            contact("a", "Zain", created = "2026-11-02T00:00:00Z"),
            contact("b", "Ranjheya", created = "2026-11-01T00:00:00Z"),
            contact("c", "Amit", created = "2026-11-03T00:00:00Z"),
        )
        val balances = mapOf("a" to 10.0, "b" to 50.0, "c" to 10.0)
        val lastDates = mapOf("a" to "2026-11-20", "b" to "2026-11-21", "c" to "")
        fun ids(sort: String) = sortContacts(rows, sort, balances, lastDates).map { it.id }
        assertEquals(listOf("a", "b", "c"), ids(ContactSort.RELEVANCE.key))
        assertEquals(listOf("c", "b", "a"), ids(ContactSort.NAME_ASC.key))
        assertEquals(listOf("a", "b", "c"), ids(ContactSort.NAME_DESC.key))
        assertEquals(listOf("c", "a", "b"), ids(ContactSort.ADDED_DESC.key))
        assertEquals(listOf("b", "a", "c"), ids(ContactSort.ADDED_ASC.key))
        assertEquals(listOf("b", "c", "a"), ids(ContactSort.BALANCE_DESC.key))
        assertEquals(listOf("c", "a", "b"), ids(ContactSort.BALANCE_ASC.key))
        assertEquals(listOf("b", "a", "c"), ids(ContactSort.RECENT_DESC.key))
        assertEquals(listOf("a", "b", "c"), ids(ContactSort.RECENT_ASC.key))
    }

    @Test
    fun `balances use the single engine and activity tracks the latest date`() {
        val entries = listOf(
            entry("e1", "c1", 100.0, "in", "2026-11-10"),
            entry("e2", "c1", 40.0, "out", "2026-11-20"),
        )
        val balances = contactBalances(listOf(contact("c1", "Ranjheya")), entries)
        assertEquals(60.0, balances["c1"]!!, 1e-9)
        val stats = activityFor(entries)
        assertEquals(2, stats.count)
        assertEquals("2026-11-20", stats.lastDate)
        assertEquals(40.0, stats.lastAmount!!, 1e-9)
    }

    @Test
    fun `soft delete writes one tombstone audit and never hard deletes`() = runBlocking {
        val source = FakeContactsSource(mutableListOf(contact("c1", "Ranjheya")))
        val repo = ContactsRepository(source, null, { "user-1" }, { NOW })
        repo.softDelete("c1", "Moved away").getOrThrow()

        assertTrue(source.hardDeletes.isEmpty())
        assertEquals(1, source.listActivities("user-1").size)
        val audit = source.listActivities("user-1").first()
        assertEquals("contact_deleted", audit.kind)
        assertEquals("c1", audit.entityId)
        assertEquals("Moved away", (audit.metadata["reason"] as? JsonPrimitive)?.content)
        assertTrue(repo.load().getOrThrow().contacts.isEmpty())
    }

    @Test
    fun `contact create and edit write audit rows`() = runBlocking {
        val source = FakeContactsSource()
        val repo = ContactsRepository(source, null, { "user-1" }, { NOW })
        repo.create(ContactInput(name = " Ranjheya ", phone = "9876543210")).getOrThrow()
        assertEquals("contact_created", source.listActivities("user-1").first().kind)
        repo.update("new-contact", ContactInput(name = "Ranjheya K", phone = "9876543210")).getOrThrow()
        assertEquals("contact_updated", source.listActivities("user-1").first().kind)
    }

    @Test
    fun `signer base must be https and validated before any request`() {
        assertTrue(validSignerUrl("https://ezfinance.example.com"))
        assertFalse(validSignerUrl("http://ezfinance.example.com"))
        assertFalse(validSignerUrl(""))
        val request = signerRequest("ledger-contacts", "image/png", 1024)
        assertEquals("ledger-contacts", request.module)
        assertEquals(1024, request.size)
    }
}
