package io.github.engineerdilnawaz.landrop

import android.Manifest
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import io.github.engineerdilnawaz.landrop.core.Message
import io.github.engineerdilnawaz.landrop.core.Node
import io.github.engineerdilnawaz.landrop.core.Notifier
import io.github.engineerdilnawaz.landrop.core.PairView
import io.github.engineerdilnawaz.landrop.core.PairedDevice

/** The process: one Node (this phone as a LANDrop) for the app's screens and its background service alike. */
class LanDropApp : Application(), Notifier {
    lateinit var node: Node
        private set
    /** The chat open on screen now, whose messages need no notification. */
    @Volatile var openChat: String? = null

    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(ON, "LANDrop is on", NotificationManager.IMPORTANCE_MIN).apply { setShowBadge(false) })
        manager.createNotificationChannel(NotificationChannel(MESSAGES, "Messages", NotificationManager.IMPORTANCE_HIGH))
        manager.createNotificationChannel(NotificationChannel(PAIRING, "Pairing requests", NotificationManager.IMPORTANCE_HIGH))
        manager.createNotificationChannel(NotificationChannel(HISTORY, "Chat history requests", NotificationManager.IMPORTANCE_HIGH))
        node = Node(this, this)
    }

    private fun open(route: String) = PendingIntent.getActivity(
        this, route.hashCode(),
        Intent(this, MainActivity::class.java).putExtra(MainActivity.ROUTE, route).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun post(id: Int, notification: android.app.Notification) {
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        NotificationManagerCompat.from(this).notify(id, notification)
    }

    override fun message(message: Message, from: PairedDevice) {
        // Settings → Notifications: none at all, or only who wrote.
        if (openChat == message.chatId || !node.store.switch("notify", true)) return
        val text = if (node.store.switch("notify_text", true)) message.text else "New message"
        post(
            message.chatId.hashCode(),
            NotificationCompat.Builder(this, MESSAGES)
                .setSmallIcon(R.drawable.ic_notify)
                .setContentTitle(from.name)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setContentIntent(open("chat/${message.chatId}"))
                .setAutoCancel(true)
                .build(),
        )
    }

    override fun pairRequest(view: PairView) {
        post(
            view.requestId.hashCode(),
            NotificationCompat.Builder(this, PAIRING)
                .setSmallIcon(R.drawable.ic_notify)
                .setContentTitle("${view.name} wants to pair")
                .setContentText("Open LANDrop to allow or decline.")
                .setContentIntent(open("devices"))
                .setAutoCancel(true)
                .setTimeoutAfter(10 * 60 * 1000L)
                .build(),
        )
    }

    override fun historyRequest(from: PairedDevice) {
        if (!node.store.switch("notify", true)) return
        post(
            "history:${from.id}".hashCode(),
            NotificationCompat.Builder(this, HISTORY)
                .setSmallIcon(R.drawable.ic_notify)
                .setContentTitle("${from.name} asks for your chat history")
                .setContentText("Open LANDrop to allow or decline.")
                .setContentIntent(open("notifications"))
                .setAutoCancel(true)
                .build(),
        )
    }

    companion object {
        const val ON = "on"
        const val MESSAGES = "messages"
        const val PAIRING = "pairing"
        const val HISTORY = "history"
    }
}
