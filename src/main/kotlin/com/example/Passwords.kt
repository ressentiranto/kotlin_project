package com.example

import at.favre.lib.crypto.bcrypt.BCrypt

object Passwords {
    fun hash(password: String): String = BCrypt.withDefaults().hashToString(12, password.toCharArray())
    fun verify(password: String, hashed: String): Boolean = BCrypt.verifyer().verify(password.toCharArray(), hashed).verified
}
