package com.example.cad.io

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Pure-Kotlin GF(2^8) Reed-Solomon RS(255, 239) Codec, R2007 (AC1021) Container Unpacker,
 * and R2007 LZ77 Bitstream Decompressor following the Open Design Specification.
 */
internal object DwgReedSolomon {

    private const val PRIMITIVE_POLY = 0x11D
    private const val N = 255
    private const val K = 239
    private const val NROOTS = 16

    private val gfExp = IntArray(512)
    private val gfLog = IntArray(256)
    private val genPoly = IntArray(NROOTS + 1)

    init {
        gfLog[0] = -1
        var x = 1
        for (i in 0 until 255) {
            gfExp[i] = x
            gfExp[i + 255] = x
            gfLog[x] = i
            x = x shl 1
            if (x >= 256) x = x xor PRIMITIVE_POLY
        }

        // Generator polynomial for fcr = 1: prod_{i=0..15} (x - alpha^(1+i))
        // Stored highest-degree first: genPoly[0] = 1 (x^16)
        val poly = IntArray(NROOTS + 1)
        poly[0] = 1
        var deg = 0
        for (i in 0 until NROOTS) {
            val root = gfExp[1 + i]
            deg++
            for (j in deg downTo 1) {
                poly[j] = poly[j] xor gfMul(poly[j - 1], root)
            }
        }
        // Reverse order so poly[0] = x^16, poly[1] = coeff(x^15), ..., poly[16] = constant
        for (i in 0..NROOTS) {
            genPoly[i] = poly[i]
        }
    }

    private fun gfMul(a: Int, b: Int): Int {
        if (a == 0 || b == 0) return 0
        return gfExp[gfLog[a] + gfLog[b]]
    }

    private fun gfDiv(a: Int, b: Int): Int {
        if (a == 0) return 0
        if (b == 0) return 0
        return gfExp[(gfLog[a] - gfLog[b] + 255) % 255]
    }

    /**
     * Encodes 239 payload bytes into a 255-byte RS(255, 239) systematic codeword (fcr = 1).
     */
    fun encodeCodeword(data239: ByteArray): ByteArray {
        val cw = ByteArray(N)
        val copyLen = minOf(data239.size, K)
        System.arraycopy(data239, 0, cw, 0, copyLen)

        val parity = IntArray(NROOTS)
        for (i in 0 until K) {
            val feedback = (cw[i].toInt() and 0xFF) xor parity[0]
            for (j in 0 until NROOTS - 1) {
                parity[j] = parity[j + 1]
            }
            parity[NROOTS - 1] = 0
            if (feedback != 0) {
                for (j in 0 until NROOTS) {
                    parity[j] = parity[j] xor gfMul(genPoly[j + 1], feedback)
                }
            }
        }
        for (j in 0 until NROOTS) {
            cw[K + j] = parity[j].toByte()
        }
        return cw
    }

    /**
     * Encodes data into [blocks] interleaved RS(255, 239) codewords.
     */
    fun encodeInterleaved(data: ByteArray, blocks: Int): ByteArray {
        val safeBlocks = blocks.coerceAtLeast(1)
        val out = ByteArray(safeBlocks * N)
        val chunk = ByteArray(K)
        for (b in 0 until safeBlocks) {
            chunk.fill(0)
            val srcStart = b * K
            if (srcStart < data.size) {
                val len = minOf(K, data.size - srcStart)
                System.arraycopy(data, srcStart, chunk, 0, len)
            }
            val cw = encodeCodeword(chunk)
            for (j in 0 until N) {
                out[j * safeBlocks + b] = cw[j]
            }
        }
        return out
    }

    /**
     * Decodes a single 255-byte RS(255, 239) codeword in place, correcting up to 8 symbol errors.
     * Returns true if codeword is valid or successfully corrected; false if uncorrectable (> 8 errors).
     */
    fun decodeCodeword(cw: ByteArray): Boolean {
        if (cw.size < N) return false
        val syndromes = IntArray(NROOTS)
        var anyError = false
        for (j in 0 until NROOTS) {
            val root = gfExp[1 + j]
            var acc = 0
            for (i in 0 until N) {
                acc = gfMul(acc, root) xor (cw[i].toInt() and 0xFF)
            }
            syndromes[j] = acc
            if (acc != 0) anyError = true
        }
        if (!anyError) return true

        // Berlekamp-Massey for error locator polynomial Lambda(x)
        var lambda = IntArray(NROOTS + 1)
        var prevB = IntArray(NROOTS + 1)
        lambda[0] = 1
        prevB[0] = 1
        var l = 0
        var m = 1
        var b = 1

        for (n in 0 until NROOTS) {
            var d = syndromes[n]
            for (i in 1..l) {
                d = d xor gfMul(lambda[i], syndromes[n - i])
            }
            if (d == 0) {
                m++
            } else {
                val next = lambda.copyOf()
                val coeff = gfDiv(d, b)
                for (i in 0..(NROOTS - m)) {
                    if (prevB[i] != 0) {
                        next[i + m] = next[i + m] xor gfMul(coeff, prevB[i])
                    }
                }
                if (2 * l <= n) {
                    l = n + 1 - l
                    prevB = lambda
                    b = d
                    m = 1
                } else {
                    m++
                }
                lambda = next
            }
        }

        if (l <= 0 || l > NROOTS / 2) return false

        // Chien search for roots X_k^-1 of Lambda(x)
        val errorPositions = ArrayList<Int>(l)
        val errorInvRoots = ArrayList<Int>(l)
        for (idx in 0 until N) {
            val power = N - 1 - idx // power of x in polynomial for byte index idx
            val xInv = gfExp[(255 - (power % 255)) % 255]
            var eval = lambda[l]
            for (deg in l - 1 downTo 0) {
                eval = gfMul(eval, xInv) xor lambda[deg]
            }
            if (eval == 0) {
                errorPositions.add(idx)
                errorInvRoots.add(xInv)
            }
        }
        if (errorPositions.size != l) return false

        // Error evaluator Omega(x) = (S(x) * Lambda(x)) mod x^NROOTS
        val omega = IntArray(NROOTS)
        for (i in 0 until NROOTS) {
            var acc = 0
            for (j in 0..minOf(i, l)) {
                acc = acc xor gfMul(syndromes[i - j], lambda[j])
            }
            omega[i] = acc
        }

        // Formal derivative Lambda'(x) (odd terms of Lambda in characteristic 2)
        // Forney formula for fcr = 1: E_k = Omega(X_k^-1) / Lambda'(X_k^-1)
        for (k in 0 until l) {
            val xInv = errorInvRoots[k]
            var num = 0
            var xPow = 1
            for (i in 0 until NROOTS) {
                if (omega[i] != 0) num = num xor gfMul(omega[i], xPow)
                xPow = gfMul(xPow, xInv)
            }
            var den = 0
            var oddPow = 1
            var i = 1
            while (i <= l) {
                if (lambda[i] != 0) den = den xor gfMul(lambda[i], oddPow)
                oddPow = gfMul(oddPow, gfMul(xInv, xInv))
                i += 2
            }
            if (den == 0) return false
            val mag = gfDiv(num, den)
            val pos = errorPositions[k]
            cw[pos] = ((cw[pos].toInt() and 0xFF) xor mag).toByte()
        }
        return true
    }

    /**
     * De-interleaves and Reed-Solomon decodes [blocks] RS(255, 239) codewords.
     */
    fun decodeInterleaved(
        encoded: ByteArray,
        encodedOffset: Int,
        blocks: Int,
        maxOutBytes: Int
    ): ByteArray {
        val safeBlocks = blocks.coerceAtLeast(1)
        val totalRsBytes = safeBlocks * N
        if (encodedOffset < 0 || encodedOffset + totalRsBytes > encoded.size) {
            return ByteArray(0)
        }
        val out = ByteArray((safeBlocks * K).coerceAtMost(maxOutBytes.coerceAtLeast(safeBlocks * K)))
        val cw = ByteArray(N)
        var outPos = 0
        for (b in 0 until safeBlocks) {
            for (j in 0 until N) {
                cw[j] = encoded[encodedOffset + j * safeBlocks + b]
            }
            decodeCodeword(cw)
            val copyLen = minOf(K, out.size - outPos)
            if (copyLen > 0) {
                System.arraycopy(cw, 0, out, outPos, copyLen)
                outPos += copyLen
            }
        }
        return if (out.size > maxOutBytes) out.copyOf(maxOutBytes) else out
    }

    // ==================== R2007 (AC1021) Stream Extractor ====================

    internal data class R2007Streams(
        val headerBytes: ByteArray,
        val classesBytes: ByteArray,
        val handlesBytes: ByteArray,
        val objectsBytes: ByteArray
    )

    private const val R2007_HEADER_FILE_OFFSET = 0x80
    private const val R2007_DATA_BASE_OFFSET = 0x480L

    fun extractR2007Streams(bytes: ByteArray): R2007Streams? {
        if (bytes.size < R2007_DATA_BASE_OFFSET.toInt()) return null

        // Decode 3-way RS(255, 239) encrypted/protected file header at 0x80
        val hdrDecoded = decodeInterleaved(bytes, R2007_HEADER_FILE_OFFSET, blocks = 3, maxOutBytes = 3 * K)
        if (hdrDecoded.size < 0x110) return null
        val hbb = ByteBuffer.wrap(hdrDecoded).order(ByteOrder.LITTLE_ENDIAN)

        val pagesMapOffset = hbb.getLong(0x38) + R2007_DATA_BASE_OFFSET
        val pagesMapFactor = hbb.getLong(0x18).toInt().coerceAtLeast(1)
        val pagesMapCompSize = hbb.getLong(0x50).toInt().coerceAtLeast(0)
        val pagesMapUncompSize = hbb.getLong(0x58).toInt().coerceIn(0, 16 * 1024 * 1024)

        val sectionsMapId = hbb.getLong(0xC0)
        val sectionsMapFactor = hbb.getLong(0xD8).toInt().coerceAtLeast(1)
        val sectionsMapCompSize = hbb.getLong(0xB0).toInt().coerceAtLeast(0)
        val sectionsMapUncompSize = hbb.getLong(0xC8).toInt().coerceIn(0, 16 * 1024 * 1024)

        val pagesMapRaw = readR2007Page(
            bytes = bytes,
            fileOffset = pagesMapOffset,
            compSize = pagesMapCompSize,
            uncompSize = pagesMapUncompSize,
            correctionFactor = pagesMapFactor
        ) ?: return null

        // Parse Pages Map: pairs of (uint64 pageSize, int64 pageId)
        val pageLocations = HashMap<Long, Pair<Long, Long>>() // pageId -> (fileOffset, pageSize)
        val pmBB = ByteBuffer.wrap(pagesMapRaw).order(ByteOrder.LITTLE_ENDIAN)
        var pmPos = 0
        var fileCursor = R2007_DATA_BASE_OFFSET
        while (pmPos + 16 <= pagesMapRaw.size) {
            val pageSize = pmBB.getLong(pmPos)
            val pageId = pmBB.getLong(pmPos + 8)
            pmPos += 16
            if (pageSize <= 0L) break
            if (pageId > 0L) {
                pageLocations[pageId] = fileCursor to pageSize
            }
            fileCursor += pageSize
        }

        val secMapLoc = pageLocations[sectionsMapId] ?: return null
        val secMapRaw = readR2007Page(
            bytes = bytes,
            fileOffset = secMapLoc.first,
            compSize = sectionsMapCompSize,
            uncompSize = sectionsMapUncompSize,
            correctionFactor = sectionsMapFactor
        ) ?: return null

        val smBB = ByteBuffer.wrap(secMapRaw).order(ByteOrder.LITTLE_ENDIAN)
        var smPos = 0
        val sections = HashMap<String, ByteArray>()

        while (smPos + 64 <= secMapRaw.size) {
            val dataSize = smBB.getLong(smPos).toInt().coerceAtLeast(0)
            val maxDecompPageSize = smBB.getLong(smPos + 8).toInt().coerceAtLeast(0x7400)
            // +16: encrypted, +24: hashcode
            val nameLenBytes = smBB.getLong(smPos + 32).toInt().coerceIn(0, 512)
            // +40: unknown, +48: encoded
            val numPages = smBB.getLong(smPos + 56).toInt().coerceIn(0, 8192)
            smPos += 64
            if (smPos + nameLenBytes > secMapRaw.size) break
            val secName = String(secMapRaw, smPos, nameLenBytes, Charsets.UTF_16LE)
                .trimEnd('\u0000')
                .trim()
            smPos += nameLenBytes

            val needed = secName in setOf("AcDb:Header", "AcDb:Classes", "AcDb:Handles", "AcDb:AcDbObjects")
            val assembled = if (needed && dataSize in 0..(128 * 1024 * 1024)) ByteArray(dataSize) else null

            for (p in 0 until numPages) {
                if (smPos + 56 > secMapRaw.size) break
                val startOffset = smBB.getLong(smPos).toInt().coerceAtLeast(0)
                val pageSize = smBB.getLong(smPos + 8).toInt().coerceIn(0, maxDecompPageSize.coerceAtLeast(0x10000))
                val pageId = smBB.getLong(smPos + 16)
                val uncompSize = smBB.getLong(smPos + 24).toInt().coerceAtLeast(0)
                val compSize = smBB.getLong(smPos + 32).toInt().coerceAtLeast(0)
                // +40: checksum, +48: crc
                smPos += 56

                if (assembled == null || assembled.isEmpty()) continue
                val pageLoc = pageLocations[pageId] ?: continue
                val pageBytes = readR2007Page(
                    bytes = bytes,
                    fileOffset = pageLoc.first,
                    compSize = compSize,
                    uncompSize = uncompSize,
                    correctionFactor = 1
                ) ?: continue
                val copyLen = minOf(pageBytes.size, pageSize, assembled.size - startOffset)
                if (copyLen > 0 && startOffset in 0 until assembled.size) {
                    System.arraycopy(pageBytes, 0, assembled, startOffset, copyLen)
                }
            }

            if (assembled != null) {
                sections[secName] = assembled
            }
        }

        val handles = sections["AcDb:Handles"] ?: return null
        val objects = sections["AcDb:AcDbObjects"] ?: return null
        return R2007Streams(
            headerBytes = sections["AcDb:Header"] ?: ByteArray(0),
            classesBytes = sections["AcDb:Classes"] ?: ByteArray(0),
            handlesBytes = handles,
            objectsBytes = objects
        )
    }

    internal fun readR2007Page(
        bytes: ByteArray,
        fileOffset: Long,
        compSize: Int,
        uncompSize: Int,
        correctionFactor: Int
    ): ByteArray? {
        if (fileOffset < 0L || fileOffset >= bytes.size.toLong()) return null
        if (uncompSize <= 0) return ByteArray(0)
        val rawSize = if (compSize > 0) compSize else uncompSize
        val baseBlocks = ((rawSize + K - 1) / K).coerceAtLeast(1)
        val blocks = baseBlocks * correctionFactor.coerceAtLeast(1)
        val decoded = decodeInterleaved(bytes, fileOffset.toInt(), blocks, rawSize)
        if (decoded.size < rawSize) return null
        return if (compSize > 0 && compSize < uncompSize) {
            decompressR2007(decoded, compSize, uncompSize)
        } else {
            if (decoded.size > uncompSize) decoded.copyOf(uncompSize) else decoded
        }
    }

    /**
     * Exact Open Design Specification R2007 (AC1021) LZ77 Decompressor.
     */
    internal fun decompressR2007(src: ByteArray, compSize: Int, decompSize: Int): ByteArray {
        val dst = ByteArray(decompSize.coerceAtLeast(0))
        if (compSize <= 0 || decompSize <= 0) return dst
        val srcEnd = compSize.coerceAtMost(src.size)
        var sIdx = 0
        var dIdx = 0

        fun nextByte(): Int = if (sIdx < srcEnd) (src[sIdx++].toInt() and 0xFF) else 0

        fun readLiteralLength(opcode: Int): Int {
            var length = (opcode and 0x0F) + 8
            if (length == 0x17) {
                var n = nextByte()
                length += n
                if (n == 0xFF) {
                    do {
                        val lo = nextByte()
                        val hi = nextByte()
                        n = (hi shl 8) or lo
                        length += n
                    } while (n == 0xFFFF && sIdx < srcEnd)
                }
            }
            return length
        }

        fun copyCompressedLiterals(count: Int) {
            var rem = count.coerceAtMost(minOf(srcEnd - sIdx, dst.size - dIdx))
            while (rem >= 4) {
                dst[dIdx] = src[sIdx]
                dst[dIdx + 1] = src[sIdx + 1]
                dst[dIdx + 2] = src[sIdx + 2]
                dst[dIdx + 3] = src[sIdx + 3]
                sIdx += 4
                dIdx += 4
                rem -= 4
            }
            when (rem) {
                3 -> {
                    dst[dIdx] = src[sIdx + 2]
                    dst[dIdx + 1] = src[sIdx + 1]
                    dst[dIdx + 2] = src[sIdx]
                    sIdx += 3
                    dIdx += 3
                }
                2 -> {
                    dst[dIdx] = src[sIdx + 1]
                    dst[dIdx + 1] = src[sIdx]
                    sIdx += 2
                    dIdx += 2
                }
                1 -> {
                    dst[dIdx++] = src[sIdx++]
                }
            }
        }

        if (sIdx < srcEnd) {
            val firstOp = nextByte()
            val initLen = if ((firstOp and 0xF0) == 0x20 && sIdx + 3 <= srcEnd) {
                sIdx += 2
                (nextByte() and 0x07).coerceAtLeast(1)
            } else {
                readLiteralLength(firstOp)
            }
            copyCompressedLiterals(initLen)
        }

        while (sIdx < srcEnd && dIdx < dst.size) {
            val opCode = nextByte()
            val high = opCode ushr 4
            if (high == 0) {
                val litLen = readLiteralLength(opCode)
                copyCompressedLiterals(litLen)
                continue
            }

            var length = 0
            var offset = 0
            var nextOp = opCode
            when {
                (nextOp and 0xF0) == 0x10 -> {
                    length = (nextOp and 0x0F) + 2
                    if (length == 0x11) {
                        var b = nextByte()
                        length += b
                        if (b == 0xFF) {
                            do {
                                val lo = nextByte()
                                val hi = nextByte()
                                b = (hi shl 8) or lo
                                length += b
                            } while (b == 0xFFFF && sIdx < srcEnd)
                        }
                    }
                    val lo = nextByte()
                    val hi = nextByte()
                    offset = ((hi shl 8) or lo) ushr 2
                    nextOp = lo
                }
                (nextOp and 0xF0) >= 0x20 -> {
                    length = (nextOp ushr 4) - 1
                    val b = nextByte()
                    offset = ((b shl 2) or ((nextOp and 0x0F) ushr 2)) + 1
                    if ((nextOp and 0x0F) < 4) {
                        offset = ((b shl 2) or (nextOp and 0x03)) + 1
                    }
                    val tailLit = nextOp and 0x03
                    if (offset > 0 && dIdx - offset >= 0) {
                        val copyCount = minOf(length, dst.size - dIdx)
                        for (i in 0 until copyCount) {
                            dst[dIdx] = dst[dIdx - offset]
                            dIdx++
                        }
                    }
                    if (tailLit > 0) copyCompressedLiterals(tailLit)
                    continue
                }
            }

            if (offset > 0 && dIdx - offset >= 0) {
                val copyCount = minOf(length, dst.size - dIdx)
                for (i in 0 until copyCount) {
                    dst[dIdx] = dst[dIdx - offset]
                    dIdx++
                }
            }
            val trailingLit = nextOp and 0x03
            if (trailingLit > 0) {
                copyCompressedLiterals(trailingLit)
            }
        }
        return dst
    }
}
