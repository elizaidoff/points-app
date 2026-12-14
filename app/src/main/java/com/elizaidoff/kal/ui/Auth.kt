package com.elizaidoff.kal.ui

import android.content.Context
import java.security.MessageDigest
import java.security.SecureRandom

/** Local sign-in: username + salted password hash, kept only on the phone. */
object Auth {
    private fun sp(ctx: Context) = ctx.getSharedPreferences("auth", Context.MODE_PRIVATE)
    private fun hash(salt: String, pw: String): String =
        MessageDigest.getInstance("SHA-256").digest((salt + ":" + pw).toByteArray()).joinToString("") { "%02x".format(it) }

    fun user(ctx: Context): String = sp(ctx).getString("user", "") ?: ""
    fun hasPassword(ctx: Context) = !sp(ctx).getString("hash", null).isNullOrBlank()

    fun set(ctx: Context, user: String, pw: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        sp(ctx).edit().putString("user", user.trim()).putString("salt", salt).putString("hash", hash(salt, pw)).apply()
    }

    fun check(ctx: Context, user: String, pw: String): Boolean {
        val s = sp(ctx)
        val salt = s.getString("salt", null) ?: return false
        return user.trim().equals(user(ctx), ignoreCase = true) && hash(salt, pw) == s.getString("hash", null)
    }

    fun clear(ctx: Context) = sp(ctx).edit().clear().apply()
}
