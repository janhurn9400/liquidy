package io.github.janhurn9400.liquidy.plugins

import java.math.BigInteger
import java.security.MessageDigest

/**
 * Ed25519 signature verification (RFC 8032 §5.1.7, straight from the RFC's reference code). Our own because the
 * platform provider only has Ed25519 on newer Android versions; minSdk is 33. Runs once per plugin download (BigInteger,
 * a few ms), so speed doesn't matter. Verification only — signing happens at build time (gradle/plugin-zip.gradle.kts).
 */
object Ed25519 {
    private val P = BigInteger.TWO.pow(255) - BigInteger.valueOf(19)
    private val Q = BigInteger.TWO.pow(252) + BigInteger("27742317777372353535851937790883648493")
    private val D = BigInteger.valueOf(-121665).mod(P) * inv(BigInteger.valueOf(121666)) % P
    private val SQRT_M1 = BigInteger.TWO.modPow((P - BigInteger.ONE) / BigInteger.valueOf(4), P)

    private class Pt(val x: BigInteger, val y: BigInteger, val z: BigInteger, val t: BigInteger)

    private val G: Pt = run {
        val y = BigInteger.valueOf(4) * inv(BigInteger.valueOf(5)) % P
        val x = recoverX(y, 0)!!
        Pt(x, y, BigInteger.ONE, x * y % P)
    }

    private fun inv(x: BigInteger) = x.modPow(P - BigInteger.TWO, P)

    private fun add(a: Pt, b: Pt): Pt {
        val aa = (a.y - a.x) * (b.y - b.x) % P
        val bb = (a.y + a.x) * (b.y + b.x) % P
        val cc = BigInteger.TWO * a.t * b.t % P * D % P
        val dd = BigInteger.TWO * a.z * b.z % P
        val e = bb - aa; val f = dd - cc; val g = dd + cc; val h = bb + aa
        return Pt(e * f % P, g * h % P, f * g % P, e * h % P)
    }

    private fun mul(s0: BigInteger, p0: Pt): Pt {
        var s = s0; var p = p0
        var q = Pt(BigInteger.ZERO, BigInteger.ONE, BigInteger.ONE, BigInteger.ZERO)
        while (s.signum() > 0) {
            if (s.testBit(0)) q = add(q, p)
            p = add(p, p); s = s.shiftRight(1)
        }
        return q
    }

    private fun equal(a: Pt, b: Pt) =
        (a.x * b.z - b.x * a.z).mod(P).signum() == 0 && (a.y * b.z - b.y * a.z).mod(P).signum() == 0

    private fun recoverX(y: BigInteger, sign: Int): BigInteger? {
        if (y >= P) return null
        val x2 = (y * y - BigInteger.ONE) * inv(D * y * y + BigInteger.ONE) % P
        if (x2.mod(P).signum() == 0) return if (sign != 0) null else BigInteger.ZERO
        var x = x2.mod(P).modPow((P + BigInteger.valueOf(3)) / BigInteger.valueOf(8), P)
        if ((x * x - x2).mod(P).signum() != 0) x = x * SQRT_M1 % P
        if ((x * x - x2).mod(P).signum() != 0) return null
        if ((if (x.testBit(0)) 1 else 0) != sign) x = P - x
        return x
    }

    private fun le(b: ByteArray) = BigInteger(1, b.reversedArray())

    private fun decompress(s: ByteArray): Pt? {
        if (s.size != 32) return null
        var y = le(s)
        val sign = if (y.testBit(255)) 1 else 0
        y = y.clearBit(255)
        val x = recoverX(y, sign) ?: return null
        return Pt(x, y, BigInteger.ONE, x * y % P)
    }

    fun verify(publicKey: ByteArray, message: ByteArray, signature: ByteArray): Boolean {
        if (publicKey.size != 32 || signature.size != 64) return false
        val a = decompress(publicKey) ?: return false
        val rs = signature.copyOfRange(0, 32)
        val r = decompress(rs) ?: return false
        val s = le(signature.copyOfRange(32, 64))
        if (s >= Q) return false
        val h = le(MessageDigest.getInstance("SHA-512").run { update(rs); update(publicKey); update(message); digest() }).mod(Q)
        return equal(mul(s, G), add(r, mul(h, a)))
    }
}
