package com.ethosprotocol

import android.content.Context
import com.ethosprotocol.api.ApiClient
import com.ethosprotocol.api.ApiResult
import com.ethosprotocol.models.Vault
import com.ethosprotocol.models.VaultStatus
import com.ethosprotocol.services.DepositPayload
import com.ethosprotocol.services.NotificationHelper
import com.ethosprotocol.services.PendingAction
import com.ethosprotocol.services.PendingActionDao
import com.ethosprotocol.services.PendingActionSyncWorker
import com.ethosprotocol.services.PendingActionType
import com.ethosprotocol.services.WithdrawPayload
import com.ethosprotocol.ui.DepositViewModel
import com.ethosprotocol.ui.WithdrawViewModel
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.slot
import io.mockk.unmockkObject
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OfflineDepositWithdrawQueueTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private val apiClient: ApiClient = mockk()
    private val pendingActionDao: PendingActionDao = mockk(relaxed = true)
    private val notificationHelper: NotificationHelper = mockk(relaxed = true)
    private val context: Context = mockk(relaxed = true)

    private lateinit var depositVm: DepositViewModel
    private lateinit var withdrawVm: WithdrawViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        mockkObject(PendingActionSyncWorker.Companion)
        every { PendingActionSyncWorker.schedule(any()) } just Runs
        coEvery { pendingActionDao.count() } returns 1
        depositVm = DepositViewModel(apiClient, pendingActionDao, notificationHelper, context)
        withdrawVm = WithdrawViewModel(apiClient, pendingActionDao, notificationHelper, context)
    }

    @After
    fun teardown() {
        Dispatchers.resetMain()
        unmockkObject(PendingActionSyncWorker.Companion)
    }

    @Test
    fun `offline deposit queues DepositPayload with stable idempotency key`() = runTest {
        val sentKey = slot<String>()
        val queuedAction = slot<PendingAction>()
        coEvery { apiClient.deposit("v1", 25_000_000L, capture(sentKey)) } returns ApiResult.NetworkUnavailable
        coEvery { pendingActionDao.insert(capture(queuedAction)) } just Runs

        depositVm.deposit("v1", "2.5")

        val action = queuedAction.captured
        assertEquals(PendingActionType.DEPOSIT, action.type)
        assertEquals("v1", action.vaultId)
        assertNull(action.dedupeKey)
        assertTrue(action.idempotencyKey.isNotBlank())
        assertEquals(sentKey.captured, action.idempotencyKey)

        val payloadJson = assertNotNull(action.payloadJson).let { action.payloadJson!! }
        val payload = Json.decodeFromString<DepositPayload>(payloadJson)
        assertEquals(DepositPayload(vaultId = "v1", amount = 25_000_000L), payload)

        verify(exactly = 1) { notificationHelper.showQueuedActions(1) }
        verify(exactly = 1) { PendingActionSyncWorker.schedule(context) }
        assertFalse(depositVm.state.value.isLoading)
        assertEquals("Offline — request queued and will retry automatically", depositVm.state.value.error)
    }

    @Test
    fun `offline withdraw queues WithdrawPayload with stable idempotency key`() = runTest {
        val sentKey = slot<String>()
        val queuedAction = slot<PendingAction>()
        coEvery { apiClient.withdraw("v1", 15_000_000L, capture(sentKey)) } returns ApiResult.NetworkUnavailable
        coEvery { pendingActionDao.insert(capture(queuedAction)) } just Runs

        withdrawVm.withdraw("v1", "1.5", vaultBalanceStroops = 50_000_000L)

        val action = queuedAction.captured
        assertEquals(PendingActionType.WITHDRAW, action.type)
        assertEquals("v1", action.vaultId)
        assertNull(action.dedupeKey)
        assertTrue(action.idempotencyKey.isNotBlank())
        assertEquals(sentKey.captured, action.idempotencyKey)

        val payloadJson = assertNotNull(action.payloadJson).let { action.payloadJson!! }
        val payload = Json.decodeFromString<WithdrawPayload>(payloadJson)
        assertEquals(WithdrawPayload(vaultId = "v1", amount = 15_000_000L), payload)

        verify(exactly = 1) { notificationHelper.showQueuedActions(1) }
        verify(exactly = 1) { PendingActionSyncWorker.schedule(context) }
        assertFalse(withdrawVm.state.value.isLoading)
        assertEquals("Offline — request queued and will retry automatically", withdrawVm.state.value.error)
    }

    @Test
    fun `successful deposit does not enqueue pending action`() = runTest {
        coEvery { apiClient.deposit("v1", 10_000_000L, any()) } returns ApiResult.Success(makeVault())

        depositVm.deposit("v1", "1.0")

        coVerify(exactly = 0) { pendingActionDao.insert(any()) }
        verify(exactly = 0) { PendingActionSyncWorker.schedule(any()) }
        assertTrue(depositVm.state.value.isSuccess)
    }

    @Test
    fun `server error on withdraw does not enqueue pending action`() = runTest {
        coEvery { apiClient.withdraw("v1", 10_000_000L, any()) } returns ApiResult.Error("Server error", 500)

        withdrawVm.withdraw("v1", "1.0", vaultBalanceStroops = 50_000_000L)

        coVerify(exactly = 0) { pendingActionDao.insert(any()) }
        verify(exactly = 0) { PendingActionSyncWorker.schedule(any()) }
        assertEquals("Server error", withdrawVm.state.value.error)
    }

    private fun makeVault() = Vault(
        id = "v1",
        owner = "GABC",
        beneficiary = "GXYZ",
        balance = 50_000_000L,
        checkInInterval = 2_592_000L,
        lastCheckIn = "2026-04-01T00:00:00Z",
        ttlRemaining = 2_592_000L,
        status = VaultStatus.active
    )
}
