package com.example

import com.example.dto.*
import com.example.model.AuditLogs
import com.example.model.OrderItems
import com.example.model.Orders
import com.example.model.Products
import com.example.model.Users
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.transactions.transaction
import java.math.BigDecimal

class AccessDeniedException : RuntimeException("No access")

fun Application.configureRouting() {
    val jwtService = JwtService(
        environment.config.property("jwt.secret").getString(),
        environment.config.property("jwt.issuer").getString(),
        environment.config.property("jwt.audience").getString()
    )

    routing {
        get("/") {
            call.respond(mapOf("message" to "Hello World!"))
        }

        route("/auth") {
            post("/register") {
                val request = call.receive<RegisterRequest>()
                require(request.name.isNotBlank()) { "Name is blank" }
                require(request.email.isNotBlank()) { "Email is blank" }
                require(request.password.length >= 4) { "Password too short" }

                val token = transaction {
                    val exists = Users.select { Users.email eq request.email }.count() > 0
                    if (exists) error("User already exists")

                    val userId = Users.insertAndGetId {
                        it[name] = request.name
                        it[email] = request.email
                        it[password] = Passwords.hash(request.password)
                        it[role] = "user"
                    }.value

                    AuditLogs.insert {
                        it[AuditLogs.userId] = userId
                        it[action] = "register"
                        it[details] = request.email
                    }

                    jwtService.createToken(userId, request.email, "user")
                }

                call.respond(HttpStatusCode.Created, AuthResponse(token))
            }

            post("/login") {
                val request = call.receive<LoginRequest>()
                val token = transaction {
                    val row = Users.select { Users.email eq request.email }.singleOrNull()
                        ?: throw IllegalArgumentException("Invalid credentials")

                    val hashed = row[Users.password]
                    if (!Passwords.verify(request.password, hashed)) {
                        throw IllegalArgumentException("Invalid credentials")
                    }
                    jwtService.createToken(row[Users.id], row[Users.email], row[Users.role])
                }
                call.respond(AuthResponse(token))
            }
        }

        route("/products") {
            get {
                val products = transaction {
                    Products.selectAll().orderBy(Products.id to SortOrder.ASC).map {
                        ProductResponse(
                            id = it[Products.id],
                            name = it[Products.name],
                            description = it[Products.description],
                            price = it[Products.price].toPlainString(),
                            stock = it[Products.stock]
                        )
                    }
                }
                call.respond(products)
            }

            get("/{id}") {
                val id = call.parameters["id"]?.toIntOrNull() ?: throw IllegalArgumentException("Invalid id")
                val product = transaction {
                    Products.select { Products.id eq id }.singleOrNull()?.let {
                        ProductResponse(
                            id = it[Products.id],
                            name = it[Products.name],
                            description = it[Products.description],
                            price = it[Products.price].toPlainString(),
                            stock = it[Products.stock]
                        )
                    }
                } ?: throw NoSuchElementException("Product not found")
                call.respond(product)
            }

            authenticate("auth-jwt") {
                post {
                    ensureAdmin(call)
                    val request = call.receive<ProductRequest>()
                    val id = transaction {
                        Products.insertAndGetId {
                            it[name] = request.name
                            it[description] = request.description
                            it[price] = BigDecimal(request.price)
                            it[stock] = request.stock
                        }.value
                    }
                    call.respond(HttpStatusCode.Created, mapOf("id" to id))
                }

                put("/{id}") {
                    ensureAdmin(call)
                    val id = call.parameters["id"]?.toIntOrNull() ?: throw IllegalArgumentException("Invalid id")
                    val request = call.receive<ProductRequest>()
                    val updated = transaction {
                        Products.update({ Products.id eq id }) {
                            it[name] = request.name
                            it[description] = request.description
                            it[price] = BigDecimal(request.price)
                            it[stock] = request.stock
                        }
                    }
                    if (updated == 0) throw NoSuchElementException("Product not found")
                    call.respond(mapOf("updated" to true))
                }

                delete("/{id}") {
                    ensureAdmin(call)
                    val id = call.parameters["id"]?.toIntOrNull() ?: throw IllegalArgumentException("Invalid id")
                    val deleted = transaction { Products.deleteWhere { Products.id eq id } }
                    if (deleted == 0) throw NoSuchElementException("Product not found")
                    call.respond(mapOf("deleted" to true))
                }
            }
        }

        authenticate("auth-jwt") {
            route("/orders") {
                post {
                    val principal = call.principal<JWTPrincipal>()!!
                    val userId = principal.userId()
                    val request = call.receive<CreateOrderRequest>()
                    require(request.items.isNotEmpty()) { "Order items are empty" }

                    val orderId = transaction {
                        var total = BigDecimal.ZERO

                        val materialized = request.items.map { item ->
                            val product = Products.select { Products.id eq item.productId }.singleOrNull()
                                ?: throw IllegalArgumentException("Product ${item.productId} not found")
                            if (product[Products.stock] < item.quantity) {
                                throw IllegalStateException("Not enough stock for product ${item.productId}")
                            }
                            val price = product[Products.price]
                            total = total.add(price.multiply(BigDecimal(item.quantity)))
                            Triple(product[Products.id], item.quantity, price)
                        }

                        val createdOrderId = Orders.insertAndGetId {
                            it[Orders.userId] = userId
                            it[status] = "created"
                            it[totalPrice] = total
                        }.value

                        materialized.forEach { (productId, quantity, price) ->
                            OrderItems.insert {
                                it[orderId] = createdOrderId
                                it[OrderItems.productId] = productId
                                it[OrderItems.quantity] = quantity
                                it[OrderItems.price] = price
                            }
                            Products.update({ Products.id eq productId }) {
                                with(SqlExpressionBuilder) {
                                    it.update(stock, stock - quantity)
                                }
                            }
                        }

                        AuditLogs.insert {
                            it[AuditLogs.userId] = userId
                            it[action] = "create_order"
                            it[details] = "order=$createdOrderId"
                        }

                        createdOrderId
                    }

                    call.respond(HttpStatusCode.Created, mapOf("orderId" to orderId))
                }

                get {
                    val principal = call.principal<JWTPrincipal>()!!
                    val userId = principal.userId()
                    val orders = transaction {
                        Orders.select { Orders.userId eq userId }.orderBy(Orders.id to SortOrder.DESC).map { order ->
                            val items = OrderItems.select { OrderItems.orderId eq order[Orders.id] }.map {
                                OrderItemResponse(
                                    productId = it[OrderItems.productId],
                                    quantity = it[OrderItems.quantity],
                                    price = it[OrderItems.price].toPlainString()
                                )
                            }
                            OrderResponse(
                                id = order[Orders.id],
                                status = order[Orders.status],
                                totalPrice = order[Orders.totalPrice].toPlainString(),
                                items = items
                            )
                        }
                    }
                    call.respond(orders)
                }

                delete("/{id}") {
                    val principal = call.principal<JWTPrincipal>()!!
                    val userId = principal.userId()
                    val id = call.parameters["id"]?.toIntOrNull() ?: throw IllegalArgumentException("Invalid id")

                    transaction {
                        val order = Orders.select { (Orders.id eq id) and (Orders.userId eq userId) }.singleOrNull()
                            ?: throw NoSuchElementException("Order not found")
                        if (order[Orders.status] == "cancelled") error("Order already cancelled")

                        val items = OrderItems.select { OrderItems.orderId eq id }.toList()
                        items.forEach { item ->
                            Products.update({ Products.id eq item[OrderItems.productId] }) {
                                with(SqlExpressionBuilder) {
                                    it.update(stock, stock + item[OrderItems.quantity])
                                }
                            }
                        }
                        Orders.update({ Orders.id eq id }) { it[status] = "cancelled" }
                        AuditLogs.insert {
                            it[AuditLogs.userId] = userId
                            it[action] = "cancel_order"
                            it[details] = "order=$id"
                        }
                    }
                    call.respond(mapOf("cancelled" to true))
                }
            }

            route("/stats") {
                get("/orders") {
                    ensureAdmin(call)
                    val stats = transaction {
                        val totalOrders = Orders.selectAll().count()
                        val createdOrders = Orders.select { Orders.status eq "created" }.count()
                        val cancelledOrders = Orders.select { Orders.status eq "cancelled" }.count()
                        val revenue = Orders
                            .slice(Orders.totalPrice.sum())
                            .selectAll()
                            .single()[Orders.totalPrice.sum()] ?: BigDecimal.ZERO

                        StatsResponse(
                            totalOrders = totalOrders,
                            totalRevenue = revenue.toPlainString(),
                            createdOrders = createdOrders,
                            cancelledOrders = cancelledOrders
                        )
                    }
                    call.respond(stats)
                }
            }
        }
    }
}

private fun ensureAdmin(call: io.ktor.server.application.ApplicationCall) {
    val principal = call.principal<JWTPrincipal>() ?: throw IllegalArgumentException("No principal")
    if (principal.userRole() != "admin") {
        throw AccessDeniedException()
    }
}
