package com.example

import com.example.model.AuditLogs
import com.example.model.OrderItems
import com.example.model.Orders
import com.example.model.Products
import com.example.model.Users
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.SchemaUtils
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import io.ktor.server.application.*

object DatabaseFactory {
    fun init(environment: ApplicationEnvironment) {
        val config = environment.config
        val jdbcUrl = config.property("database.jdbcUrl").getString()
        val user = config.property("database.user").getString()
        val password = config.property("database.password").getString()

        Database.connect(
            url = jdbcUrl,
            driver = "org.postgresql.Driver",
            user = user,
            password = password
        )

        transaction {
            SchemaUtils.create(Users, Products, Orders, OrderItems, AuditLogs)
            seedAdminIfNeeded()
            seedProductsIfNeeded()
        }
    }

    private fun seedAdminIfNeeded() {
        val adminExists = Users.select { Users.email eq "admin@example.com" }.count() > 0
        if (!adminExists) {
            Users.insert {
                it[name] = "Admin"
                it[email] = "admin@example.com"
                it[password] = Passwords.hash("admin123")
                it[role] = "admin"
            }
        }
    }

    private fun seedProductsIfNeeded() {
        if (Products.selectAll().count() == 0L) {
            Products.insert {
                it[name] = "Keyboard"
                it[description] = "Mechanical keyboard"
                it[price] = java.math.BigDecimal("99.99")
                it[stock] = 10
            }
            Products.insert {
                it[name] = "Mouse"
                it[description] = "Wireless mouse"
                it[price] = java.math.BigDecimal("49.90")
                it[stock] = 12
            }
        }
    }
}
