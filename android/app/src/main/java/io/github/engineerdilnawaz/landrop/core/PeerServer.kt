package io.github.engineerdilnawaz.landrop.core

import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.cio.CIO
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.plugins.origin
import io.ktor.server.request.httpMethod
import io.ktor.server.request.path
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.response.header
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException

/**
 * What other LANDrops call on this phone: the same routes a laptop answers for pairing and paired chats. Each
 * request is handled on `loop`, one step at a time, as the laptops' server handles them.
 */
class PeerServer(
    private val loop: CoroutineDispatcher,
    private val pairing: Pairing,
    private val paired: Paired,
    private val health: () -> Health,
    private val photo: () -> Photo?,
) {
    private var server: EmbeddedServer<*, *>? = null

    /** Starts on LANDrop's usual port if it's free, any port otherwise; returns the port. */
    suspend fun start(): Int {
        for (port in listOf(DEFAULT_PORT, 0)) {
            try {
                val s = embeddedServer(CIO, port = port, host = "0.0.0.0") { routing { routes() } }
                s.startSuspend(wait = false)
                server = s
                return s.engine.resolvedConnectors().first().port
            } catch (e: Exception) {
                if (port == 0) throw e
            }
        }
        error("unreachable")
    }

    fun stop() = server?.stop(500, 1000)

    private val ApplicationCall.address get() = request.origin.remoteAddress.removePrefix("::ffff:")

    private suspend fun ApplicationCall.text() = receive<ByteArray>().decodeToString()

    /** Runs `handle` on the loop, answering its result as JSON (or 204), a PeerError as its status and message. */
    private suspend fun <T> ApplicationCall.answer(out: KSerializer<T>?, handle: suspend () -> T) {
        try {
            val result = withContext(loop) { handle() }
            if (out == null || result == null) respond(HttpStatusCode.NoContent)
            else respondText(wire.encodeToString(out, result), ContentType.Application.Json)
        } catch (e: PeerError) {
            respondText(wire.encodeToString(ErrorBody.serializer(), ErrorBody(e.message)), ContentType.Application.Json, HttpStatusCode.fromValue(e.status))
        } catch (e: SerializationException) {
            respondText(wire.encodeToString(ErrorBody.serializer(), ErrorBody("Invalid request")), ContentType.Application.Json, HttpStatusCode.BadRequest)
        } catch (e: IllegalArgumentException) {
            respondText(wire.encodeToString(ErrorBody.serializer(), ErrorBody("Invalid request")), ContentType.Application.Json, HttpStatusCode.BadRequest)
        }
    }

    private fun <T> parse(s: KSerializer<T>, text: String) = wire.decodeFromString(s, text)

    private fun io.ktor.server.routing.Route.routes() {
        get(Routes.HEALTH) { call.respondText(wire.encodeToString(Health.serializer(), health()), ContentType.Application.Json) }
        // This phone's photo, the face others show next to its name. None: they draw its default face.
        get(Routes.PEER_AVATAR) {
            val own = withContext(Dispatchers.IO) { photo() } ?: return@get call.respond(HttpStatusCode.NotFound)
            call.response.header("x-content-type-options", "nosniff")
            call.response.header("cache-control", "no-store")
            call.respondBytes(own.bytes, ContentType.parse(own.type))
        }
        post(Routes.PAIR_INCOMING) {
            val body = call.text()
            try {
                withContext(loop) { pairing.incoming(parse(PairStart.serializer(), body), call.address) }
                call.respondText("{}", ContentType.Application.Json, HttpStatusCode.Accepted)
            } catch (e: Exception) {
                call.answer<Unit>(null) { throw e }
            }
        }
        post(Routes.PAIR_COMMIT) { val b = call.text(); call.answer(PairReveal.serializer()) { pairing.commit(parse(PairCommit.serializer(), b), call.address) } }
        post(Routes.PAIR_REVEAL) { val b = call.text(); call.answer<Unit>(null) { pairing.reveal(parse(PairReveal.serializer(), b), call.address) } }
        post(Routes.PAIR_CONFIRM) { val b = call.text(); call.answer<Unit>(null) { pairing.confirm(parse(PairConfirm.serializer(), b), call.address) } }
        post(Routes.PAIR_PASSKEY_COMMIT) { val b = call.text(); call.answer(PasskeyCommitted.serializer()) { pairing.passkeyCommit(parse(PasskeyCommit.serializer(), b), call.address) } }
        post(Routes.PAIR_PASSKEY_REVEAL) { val b = call.text(); call.answer(PasskeyAnswer.serializer()) { pairing.passkeyReveal(parse(PasskeyReveal.serializer(), b), call.address) } }
        post(Routes.PAIR_CANCEL) { val b = call.text(); call.answer<Unit>(null) { pairing.cancelled(parse(PairCancel.serializer(), b), call.address) } }
        post(Routes.PEER_EVENTS) {
            val body = call.text()
            val headers = call.request.headers
            val request = SignedRequest(call.request.httpMethod.value, call.request.path(), body, { headers[it] }, call.address)
            call.answer<Unit>(null) { paired.receive(request) }
        }
    }

    companion object {
        const val DEFAULT_PORT = 4545
    }
}
