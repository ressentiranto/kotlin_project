package com.example

import io.ktor.client.request.*
import io.ktor.http.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.server.testing.*
import kotlin.test.Test
import kotlin.test.assertEquals

class ApplicationTest {
    @Test
    fun testRoot() = testApplication {
        application {
            routing {
                get("/") { call.respondText("ok") }
            }
        }
        val response = client.get("/")
        assertEquals(HttpStatusCode.OK, response.status)
    }
}
