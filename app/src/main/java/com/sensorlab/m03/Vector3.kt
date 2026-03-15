package com.sensorlab.m03

import kotlin.math.sqrt

data class Vector3(val x: Float, val y: Float, val z: Float) {

    operator fun plus(other: Vector3) = Vector3(x + other.x, y + other.y, z + other.z)
    operator fun minus(other: Vector3) = Vector3(x - other.x, y - other.y, z - other.z)
    operator fun times(scalar: Float) = Vector3(x * scalar, y * scalar, z * scalar)
    operator fun unaryMinus() = Vector3(-x, -y, -z)

    fun length() = sqrt((x * x + y * y + z * z).toDouble()).toFloat()

    fun toFloatArray() = floatArrayOf(x, y, z)

    companion object {
        val ZERO = Vector3(0f, 0f, 0f)
        val FORWARD = Vector3(0f, 0f, 1f)
    }
}

fun normalize(v: Vector3): Vector3 {
    val len = v.length().coerceAtLeast(1e-7f)
    return Vector3(v.x / len, v.y / len, v.z / len)
}

fun lerp(a: Vector3, b: Vector3, t: Float): Vector3 =
    Vector3(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, a.z + (b.z - a.z) * t)
