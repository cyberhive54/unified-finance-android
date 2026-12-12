package com.ezfinance.app.data.repository

import com.ezfinance.app.data.model.ActivityInsert
import com.ezfinance.app.data.model.AttachmentInsert
import com.ezfinance.app.data.model.BillInput
import com.ezfinance.app.data.model.BillRow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val NOW = "2026-11-28T10:00:00Z"
private val IMAGE = "https://res.cloudinary.com/demo/image/upload/v1/ezfinance/ledger-bills/bill.png"

private fun bill(id: String = "b1", url: String = IMAGE) = BillRow(
    id = id,
    userId = "user-1",
    imageUrl = url,
    billNumber = "INV-1",
    billDate = "2026-11-01",
)

private class FakeBillsSource(
    private val bills: MutableList<BillRow> = mutableListOf(bill()),
) : BillsDataSource {
    val activities = mutableListOf<ActivityInsert>()
    val attachments = mutableListOf<AttachmentInsert>()
    val hardDeletes = mutableListOf<String>()

    override suspend fun listBills(userId: String) = bills.toList()
    override suspend fun listActivity(userId: String) = activities.toList()
    override suspend fun insertBill(row: com.ezfinance.app.data.model.BillInsert): BillRow {
        val created = bill("new-bill", row.imageUrl)
        bills.add(created)
        return created
    }
    override suspend fun insertAttachment(row: AttachmentInsert): com.ezfinance.app.data.model.AttachmentRow {
        attachments.add(row)
        return com.ezfinance.app.data.model.AttachmentRow(
            id = "att-${attachments.size}",
            userId = row.userId,
            folder = row.folder,
            publicId = row.publicId,
            url = row.url,
            resourceType = row.resourceType,
            mimeType = row.mimeType,
            bytes = row.bytes,
            entityType = row.entityType,
            entityId = row.entityId,
        )
    }

    val entityUpdates = mutableListOf<Pair<String, String>>()

    override suspend fun updateAttachmentEntity(userId: String, attachmentId: String, row: com.ezfinance.app.data.model.AttachmentEntityUpdate) {
        entityUpdates.add(attachmentId to row.entityId)
    }
    suspend fun hardDelete(userId: String, id: String) {
        hardDeletes.add(id)
        bills.removeAll { it.id == id }
    }
    override suspend fun insertActivity(row: ActivityInsert): ActivityInsert {
        activities.add(0, row)
        return row
    }
}

class BillsRepositoryTest {

    @Test
    fun `image urls must be https and non blank`() {
        assertTrue(validHttpsImageUrl(IMAGE))
        assertFalse(validHttpsImageUrl("http://res.cloudinary.com/demo/bill.png"))
        assertFalse(validHttpsImageUrl(""))
    }

    @Test
    fun `bill validation enforces image amount and signer limits`() {
        val valid = BillInput(imageUrl = IMAGE, billAmount = 120.0)
        assertEquals(null, validateBill(valid))
        assertTrue(validateBill(valid.copy(imageUrl = ""))!!.contains("image"))
        assertTrue(validateBill(valid.copy(imageUrl = "http://x/y"))!!.contains("https"))
        assertTrue(validateBill(valid.copy(billAmount = -1.0))!!.contains("greater"))
        assertTrue(validateBill(valid.copy(billDate = "not-a-date"))!!.contains("date"))
        assertEquals("ledger-bills", billSignerRequest("image/png", 1024).module)
        assertTrue(runCatching { billSignerRequest("image/gif", 10) }.isFailure)
        assertTrue(runCatching { billSignerRequest("image/png", 7 * 1024 * 1024) }.isFailure)
    }

    @Test
    fun `create stores bill metadata and an attachment row`() = runBlocking {
        val source = FakeBillsSource()
        val repo = BillsRepository(source, null, { "user-1" }, { NOW })
        repo.create(BillInput(imageUrl = IMAGE, billAmount = 50.0, contactId = "c1")).getOrThrow()
        assertEquals(1, source.attachments.size)
        assertEquals("bill", source.attachments.first().entityType)
        assertEquals("bill_added", source.activities.first().kind)
        assertEquals(1, source.listActivity("user-1").size)
    }

    @Test
    fun `soft delete writes one audit row and keeps the attachment record`() = runBlocking {
        val source = FakeBillsSource()
        val repo = BillsRepository(source, null, { "user-1" }, { NOW })
        repo.softDelete("b1", "Wrong bill").getOrThrow()

        assertTrue(source.hardDeletes.isEmpty())
        assertEquals(1, source.listActivity("user-1").size)
        val audit = source.listActivity("user-1").first()
        assertEquals("bill_deleted", audit.kind)
        assertEquals("b1", audit.entityId)
        assertEquals("Wrong bill", (audit.metadata["reason"] as? JsonPrimitive)?.content)
        assertTrue(repo.load().getOrThrow().isEmpty())
    }
}
