package com.example.dto

import kotlinx.serialization.Serializable

@Serializable
data class RegisterRequest(val name: String, val email: String, val password: String)

@Serializable
data class LoginRequest(val email: String, val password: String)

@Serializable
data class AuthResponse(val token: String)

@Serializable
data class ProductRequest(
    val name: String,
    val description: String,
    val price: String,
    val stock: Int
)

@Serializable
data class OrderItemRequest(val productId: Int, val quantity: Int)

@Serializable
data class CreateOrderRequest(val items: List<OrderItemRequest>)

@Serializable
data class ProductResponse(
    val id: Int,
    val name: String,
    val description: String,
    val price: String,
    val stock: Int
)

@Serializable
data class OrderItemResponse(
    val productId: Int,
    val quantity: Int,
    val price: String
)

@Serializable
data class OrderResponse(
    val id: Int,
    val status: String,
    val totalPrice: String,
    val items: List<OrderItemResponse>
)

@Serializable
data class StatsResponse(
    val totalOrders: Long,
    val totalRevenue: String,
    val createdOrders: Long,
    val cancelledOrders: Long
)
