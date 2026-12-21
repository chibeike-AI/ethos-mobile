package com.ethosprotocol.services

import com.ethosprotocol.notifications.NotificationDeliveryLog
import com.ethosprotocol.notifications.NotificationHelper
import com.google.firebase.messaging.RemoteMessage
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Before
import org.junit.Test

class TTLFirebaseMessagingServiceTest {

    private lateinit var notificationHelper: NotificationHelper
    private lateinit var deliveryLog: NotificationDeliveryLog
    private lateinit var service: TTLFirebaseMessagingService

    @Before
    fun setUp() {
        notificationHelper = mockk(relaxed = true)
        deliveryLog = mockk(relaxed = true)
        service = TTLFirebaseMessagingService()
        service.notificationHelper = notificationHelper
        service.deliveryLog = deliveryLog
    }

    private fun buildMessage(type: String, vaultId: String = "vault-123"): RemoteMessage {
        return RemoteMessage.Builder("sender-id@gcm.googleapis.com")
            .setMessageId("msg-$type-$vaultId")
            .addData("type", type)
            .addData("vault_id", vaultId)
            .build()
    }

    @Test
    fun `vault_expired push already delivered via WebSocket is suppressed`() {
        every { service.wasRecentlyDeliveredViaWebSocket("vault_expired", "vault-123") } returns true

        service.onMessageReceived(buildMessage("vault_expired"))

        verify(exactly = 0) { notificationHelper.show(any(), any(), any()) }
        verify(exactly = 1) {
            deliveryLog.record(
                kind = NotificationDeliveryLog.Kind.SUPPRESSED,
                source = NotificationDeliveryLog.Source.PUSH,
                type = "vault_expired",
                vaultId = "vault-123"
            )
        }
    }

    @Test
    fun `vault_released push already delivered via WebSocket is suppressed`() {
        every { service.wasRecentlyDeliveredViaWebSocket("vault_released", "vault-456") } returns true

        service.onMessageReceived(buildMessage("vault_released", "vault-456"))

        verify(exactly = 0) { notificationHelper.show(any(), any(), any()) }
        verify(exactly = 1) {
            deliveryLog.record(
                kind = NotificationDeliveryLog.Kind.SUPPRESSED,
                source = NotificationDeliveryLog.Source.PUSH,
                type = "vault_released",
                vaultId = "vault-456"
            )
        }
    }

    @Test
    fun `vault_expired push with no prior WebSocket delivery is shown`() {
        every { service.wasRecentlyDeliveredViaWebSocket("vault_expired", "vault-789") } returns false

        service.onMessageReceived(buildMessage("vault_expired", "vault-789"))

        verify(exactly = 1) { notificationHelper.show(any(), any(), any()) }
        verify(exactly = 1) {
            deliveryLog.record(
                kind = NotificationDeliveryLog.Kind.SHOWN,
                source = NotificationDeliveryLog.Source.PUSH,
                type = "vault_expired",
                vaultId = "vault-789"
            )
        }
    }

    @Test
    fun `vault_released push with no prior WebSocket delivery is shown`() {
        every { service.wasRecentlyDeliveredViaWebSocket("vault_released", "vault-000") } returns false

        service.onMessageReceived(buildMessage("vault_released", "vault-000"))

        verify(exactly = 1) { notificationHelper.show(any(), any(), any()) }
        verify(exactly = 1) {
            deliveryLog.record(
                kind = NotificationDeliveryLog.Kind.SHOWN,
                source = NotificationDeliveryLog.Source.PUSH,
                type = "vault_released",
                vaultId = "vault-000"
            )
        }
    }

    @Test
    fun `every arrival is recorded including suppressed ones`() {
        every { service.wasRecentlyDeliveredViaWebSocket("vault_expired", "vault-a") } returns true
        every { service.wasRecentlyDeliveredViaWebSocket("vault_released", "vault-b") } returns false

        service.onMessageReceived(buildMessage("vault_expired", "vault-a"))
        service.onMessageReceived(buildMessage("vault_released", "vault-b"))

        verify(exactly = 1) {
            deliveryLog.record(
                kind = NotificationDeliveryLog.Kind.SUPPRESSED,
                source = NotificationDeliveryLog.Source.PUSH,
                type = "vault_expired",
                vaultId = "vault-a"
            )
        }
        verify(exactly = 1) {
            deliveryLog.record(
                kind = NotificationDeliveryLog.Kind.SHOWN,
                source = NotificationDeliveryLog.Source.PUSH,
                type = "vault_released",
                vaultId = "vault-b"
            )
        }
        verify(exactly = 2) {
            deliveryLog.record(
                kind = any(),
                source = NotificationDeliveryLog.Source.PUSH,
                type = any(),
                vaultId = any()
            )
        }
    }
}