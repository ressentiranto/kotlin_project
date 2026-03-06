package com.example.model

import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.javatime.datetime
import java.time.LocalDateTime

object AuditLogs : Table("audit_logs") {
    val id = integer("id").autoIncrement()
    val userId = integer("user_id").nullable().index()
    val action = varchar("action", 255)
    val details = text("details").nullable()
    val createdAt = datetime("created_at").default(LocalDateTime.now())

    override val primaryKey = PrimaryKey(id)
}
