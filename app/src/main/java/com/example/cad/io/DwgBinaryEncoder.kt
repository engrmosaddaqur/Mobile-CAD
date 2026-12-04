package com.example.cad.io

import com.example.cad.model.AciColors
import com.example.cad.model.CadBlockDefinition
import com.example.cad.model.CadDocument
import com.example.cad.model.CadEntity
import com.example.cad.model.CadEntity.*
import com.example.cad.model.CadLayer
import com.example.cad.model.DimensionType
import com.example.cad.model.Vec2
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.hypot

/**
 * Pure-Kotlin Binary DWG Bitstream Writer & AutoCAD R2000 (AC1015) Container Encoder.
 *
 * Follows Open Design Specification for AC1015 (.dwg) sections:
 * - File Header (`0x00..0x45`) with section locators (Header Vars, Classes, Handles) & CRC-16
 * - Classes Section (Record 1)
 * - Layer (51), BlockHeader (49), and 2D Entity Object Records in Object Stream
 * - Handles Section (Record 2) with big-endian block sizes, UMC/MC deltas & CRC-16
 */
internal class DwgBitWriter {
    private val bytes = ArrayList<Byte>(128)
    private var currentByte = 0
    private var bitsUsed = 0

    val totalBitsWritten: Long
        get() = bytes.size.toLong() * 8L + bitsUsed.toLong()

    fun writeBit(bit: Int) {
        currentByte = (currentByte shl 1) or (bit and 1)
        bitsUsed++
        if (bitsUsed == 8) {
            bytes.add(currentByte.toByte())
            currentByte = 0
            bitsUsed = 0
        }
    }

    fun writeBits(value: Int, count: Int) {
        for (i in (count - 1) downTo 0) {
            writeBit((value ushr i) and 1)
        }
    }

    fun writeRawByte(b: Int) {
        if (bitsUsed == 0) {
            bytes.add((b and 0xFF).toByte())
        } else {
            writeBits(b and 0xFF, 8)
        }
    }

    fun writeRawBytes(data: ByteArray) {
        for (b in data) writeRawByte(b.toInt() and 0xFF)
    }

    fun writeRawShortLE(v: Int) {
        writeRawByte(v and 0xFF)
        writeRawByte((v ushr 8) and 0xFF)
    }

    fun writeRawIntLE(v: Int) {
        writeRawByte(v and 0xFF)
        writeRawByte((v ushr 8) and 0xFF)
        writeRawByte((v ushr 16) and 0xFF)
        writeRawByte((v ushr 24) and 0xFF)
    }

    fun writeRawDoubleLE(d: Double) {
        val safe = if (d.isFinite()) d else 0.0
        val bits = java.lang.Double.doubleToRawLongBits(safe)
        for (i in 0 until 8) {
            writeRawByte(((bits ushr (i * 8)) and 0xFFL).toInt())
        }
    }

    fun write2RD(p: Vec2) {
        writeRawDoubleLE(p.x)
        writeRawDoubleLE(p.y)
    }

    fun writeBB(bb: Int) = writeBits(bb and 3, 2)

    fun writeBS(v: Int) {
        when {
            v == 0 -> writeBB(2)
            v == 256 -> writeBB(3)
            v in 0..255 -> {
                writeBB(1)
                writeRawByte(v)
            }
            else -> {
                writeBB(0)
                writeRawShortLE(v)
            }
        }
    }

    fun writeBL(v: Int) {
        when {
            v == 0 -> writeBB(2)
            v == 468 -> writeBB(3)
            v in 0..255 -> {
                writeBB(1)
                writeRawByte(v)
            }
            else -> {
                writeBB(0)
                writeRawIntLE(v)
            }
        }
    }

    fun writeBD(d: Double) {
        when {
            d == 0.0 -> writeBB(2)
            d == 1.0 -> writeBB(1)
            else -> {
                writeBB(0)
                writeRawDoubleLE(d)
            }
        }
    }

    fun write3BD(x: Double, y: Double, z: Double = 0.0) {
        writeBD(x)
        writeBD(y)
        writeBD(z)
    }

    fun writeTV(text: String) {
        val raw = text.toByteArray(Charsets.UTF_8)
        val len = raw.size.coerceAtMost(32767)
        writeBS(len)
        for (i in 0 until len) {
            writeRawByte(raw[i].toInt() and 0xFF)
        }
    }

    fun writeHandle(code: Int, value: Long) {
        writeBits(code and 0xF, 4)
        if (value == 0L) {
            writeBits(0, 4)
            return
        }
        val tmp = ByteArray(8)
        var v = value
        var len = 0
        while (v != 0L && len < 8) {
            tmp[len++] = (v and 0xFFL).toByte()
            v = v ushr 8
        }
        writeBits(len, 4)
        for (i in (len - 1) downTo 0) {
            writeRawByte(tmp[i].toInt() and 0xFF)
        }
    }

    fun writeMS(v: Int) {
        var remaining = v.coerceAtLeast(0)
        do {
            var word = remaining and 0x7FFF
            remaining = remaining ushr 15
            if (remaining > 0) word = word or 0x8000
            writeRawShortLE(word)
        } while (remaining > 0)
    }

    fun toByteArray(): ByteArray {
        val copy = bytes.toMutableList()
        if (bitsUsed > 0) {
            copy.add((currentByte shl (8 - bitsUsed)).toByte())
        }
        return copy.toByteArray()
    }
}

object DwgBinaryEncoder {

    private val FILE_HEADER_SENTINEL = byteArrayOf(
        0x95.toByte(), 0xA0.toByte(), 0x4E.toByte(), 0x28.toByte(),
        0x99.toByte(), 0x82.toByte(), 0x1A.toByte(), 0xE5.toByte(),
        0x5E.toByte(), 0x41.toByte(), 0xE0.toByte(), 0x5F.toByte(),
        0x9D.toByte(), 0x3A.toByte(), 0x4D.toByte(), 0x00.toByte()
    )

    private val HEADER_START_SENTINEL = byteArrayOf(
        0xCF.toByte(), 0x7B.toByte(), 0x1F.toByte(), 0x23.toByte(),
        0xFD.toByte(), 0xDE.toByte(), 0x38.toByte(), 0xA9.toByte(),
        0x5F.toByte(), 0x7C.toByte(), 0x68.toByte(), 0xB8.toByte(),
        0x4E.toByte(), 0x6D.toByte(), 0x33.toByte(), 0x50.toByte()
    )

    private val HEADER_END_SENTINEL = byteArrayOf(
        0x30.toByte(), 0x84.toByte(), 0xE0.toByte(), 0xDC.toByte(),
        0x02.toByte(), 0x21.toByte(), 0xC7.toByte(), 0x56.toByte(),
        0xA0.toByte(), 0x83.toByte(), 0x97.toByte(), 0x47.toByte(),
        0xB1.toByte(), 0x92.toByte(), 0xCC.toByte(), 0xAF.toByte()
    )

    private val CLASSES_START_SENTINEL = byteArrayOf(
        0x8D.toByte(), 0xA1.toByte(), 0xC4.toByte(), 0xB8.toByte(),
        0xC4.toByte(), 0xA9.toByte(), 0xF8.toByte(), 0xC5.toByte(),
        0xC0.toByte(), 0xDC.toByte(), 0xF4.toByte(), 0x5F.toByte(),
        0xE7.toByte(), 0xCF.toByte(), 0xB6.toByte(), 0x8A.toByte()
    )

    private val CLASSES_END_SENTINEL = byteArrayOf(
        0x72.toByte(), 0x5E.toByte(), 0x3B.toByte(), 0x47.toByte(),
        0x3B.toByte(), 0x56.toByte(), 0x07.toByte(), 0x3A.toByte(),
        0x3F.toByte(), 0x23.toByte(), 0x0B.toByte(), 0xA0.toByte(),
        0x18.toByte(), 0x30.toByte(), 0x49.toByte(), 0x75.toByte()
    )

    fun encode(doc: CadDocument): ByteArray {
        val out = ByteArrayOutputStream(8192)

        // Reserve 0x80 file header bytes (written cleanly at end once section offsets are known)
        out.write(ByteArray(0x80))

        // Record 0: Header Variables section (with Mobile CAD $INSUNITS tag)
        val headerVarsOff = out.size()
        val headerVarsSection = buildHeaderVarsSection(doc)
        out.write(headerVarsSection)

        // Record 1: Classes Section (registers HATCH & MLINE)
        val classesOff = out.size()
        val classesSection = buildClassesSection()
        out.write(classesSection)

        // Object stream (starting cleanly aligned at >= 0x200)
        while (out.size() < 0x200) out.write(0)

        var nextHandle = 2L
        val handleOffsets = ArrayList<Pair<Long, Long>>()
        val layerHandles = LinkedHashMap<String, Long>()
        val blockHandles = LinkedHashMap<String, Long>()

        val effectiveLayers = if (doc.layers.any { it.name.equals("0", ignoreCase = true) }) {
            doc.layers
        } else {
            listOf(CadLayer("0")) + doc.layers
        }

        // 1. Write Layers (typeCode = 51)
        for (layer in effectiveLayers) {
            val h = nextHandle++
            layerHandles[layer.name] = h
            val off = out.size().toLong()
            val frame = encodeLayerObject(h, layer)
            out.write(frame)
            handleOffsets.add(h to off)
        }
        val defaultLayerHandle = layerHandles["0"] ?: layerHandles.values.first()

        // 2. Write Block Headers (49) + BLOCK (4) + Member Entities + ENDBLK (5)
        for ((blockName, blockDef) in doc.blocks) {
            val hHdr = nextHandle++
            blockHandles[blockName] = hHdr
            out.size().toLong().let { off ->
                out.write(encodeBlockHeaderObject(hHdr, blockName))
                handleOffsets.add(hHdr to off)
            }

            val hBlk = nextHandle++
            out.size().toLong().let { off ->
                out.write(encodeBlockBeginObject(hBlk, blockName, blockDef.basePoint, hHdr, defaultLayerHandle))
                handleOffsets.add(hBlk to off)
            }

            for (member in blockDef.entities) {
                val mLayerHandle = layerHandles[member.layerName]
                    ?: layerHandles.entries.firstOrNull { it.key.equals(member.layerName, ignoreCase = true) }?.value
                    ?: defaultLayerHandle
                val frames = encodeEntityFrames(member, nextHandle, mLayerHandle, blockHandles, ownerHandle = hHdr)
                for ((h, frameBytes) in frames) {
                    val off = out.size().toLong()
                    out.write(frameBytes)
                    handleOffsets.add(h to off)
                    nextHandle = maxOf(nextHandle, h + 1L)
                }
            }

            val hEnd = nextHandle++
            out.size().toLong().let { off ->
                out.write(encodeBlockEndObject(hEnd, hHdr, defaultLayerHandle))
                handleOffsets.add(hEnd to off)
            }
        }

        // 3. Write Model Space Entities
        for (entity in doc.entities) {
            val layerHandle = layerHandles[entity.layerName]
                ?: layerHandles.entries.firstOrNull { it.key.equals(entity.layerName, ignoreCase = true) }?.value
                ?: defaultLayerHandle

            val frames = encodeEntityFrames(entity, nextHandle, layerHandle, blockHandles)
            for ((h, frameBytes) in frames) {
                val off = out.size().toLong()
                out.write(frameBytes)
                handleOffsets.add(h to off)
                nextHandle = maxOf(nextHandle, h + 1L)
            }
        }

        // Record 2: AcDb:Handles section
        val handlesOff = out.size()
        val handlesSection = buildHandlesSection(handleOffsets)
        out.write(handlesSection)

        val full = out.toByteArray()

        // Populate AC1015 file header (0x00..0x45)
        "AC1015".toByteArray(Charsets.US_ASCII).copyInto(full, 0)
        full[0x0B] = 0x0F
        full[0x0C] = 0x01
        val hbb = ByteBuffer.wrap(full).order(ByteOrder.LITTLE_ENDIAN)
        hbb.putShort(0x13, 30) // ANSI_1252 codepage
        hbb.putInt(0x15, 3) // 3 section locators

        fun putLocator(slot: Int, recNo: Int, seeker: Int, size: Int) {
            val p = 0x19 + slot * 9
            full[p] = recNo.toByte()
            hbb.putInt(p + 1, seeker)
            hbb.putInt(p + 5, size)
        }
        putLocator(0, 0, headerVarsOff, headerVarsSection.size)
        putLocator(1, 1, classesOff, classesSection.size)
        putLocator(2, 2, handlesOff, handlesSection.size)

        val hdrCrc = dwgCrc16(full, 0, 0x34)
        hbb.putShort(0x34, hdrCrc.toShort())
        FILE_HEADER_SENTINEL.copyInto(full, 0x36)

        return full
    }

    private fun buildHeaderVarsSection(doc: CadDocument): ByteArray {
        val core = DwgBitWriter().apply {
            writeBD(0.0)
            writeBD(0.0)
            writeBD(0.0)
            writeBD(0.0)
            writeTV("")
            writeTV("")
            writeTV("")
            writeTV("")
            writeBL(0)
            writeBL(0)
        }.toByteArray()

        // Append byte-aligned Mobile CAD $INSUNITS marker ("MCU1" + dxfCode byte)
        val body = core + byteArrayOf(0x4D, 0x43, 0x55, 0x31, doc.units.dxfCode.toByte())

        val out = ByteArrayOutputStream(16 + 4 + body.size + 2 + 16)
        out.write(HEADER_START_SENTINEL)
        val sizeBytes = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(body.size).array()
        out.write(sizeBytes)
        out.write(body)
        val crcInput = sizeBytes + body
        val crc = dwgCrc16(crcInput)
        out.write(crc and 0xFF)
        out.write((crc ushr 8) and 0xFF)
        out.write(HEADER_END_SENTINEL)
        return out.toByteArray()
    }

    private fun buildClassesSection(): ByteArray {
        val body = DwgBitWriter().apply {
            // Class 500: HATCH
            writeBS(500)
            writeBS(0)
            writeTV("AcDbHatch")
            writeTV("AcDbHatch")
            writeTV("HATCH")
            writeBit(0)
            writeBS(0x1F2)
            // Class 501: MLINE
            writeBS(501)
            writeBS(0)
            writeTV("AcDbMline")
            writeTV("AcDbMline")
            writeTV("MLINE")
            writeBit(0)
            writeBS(0x1F2)
        }.toByteArray()

        val sizeBytes = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(body.size).array()
        val out = ByteArrayOutputStream(16 + 4 + body.size + 2 + 16)
        out.write(CLASSES_START_SENTINEL)
        out.write(sizeBytes)
        out.write(body)
        val crc = dwgCrc16(sizeBytes + body)
        out.write(crc and 0xFF)
        out.write((crc ushr 8) and 0xFF)
        out.write(CLASSES_END_SENTINEL)
        return out.toByteArray()
    }

    private fun buildObjectFrame(
        typeCode: Int,
        writeData: (DwgBitWriter) -> Unit,
        writeHandles: ((DwgBitWriter) -> Unit)? = null
    ): ByteArray {
        val typeHeader = DwgBitWriter().apply { writeBS(typeCode) }
        val dataOnly = DwgBitWriter().apply { writeData(this) }
        val handleBitOffset = typeHeader.totalBitsWritten + 32L + dataOnly.totalBitsWritten

        val combined = DwgBitWriter().apply {
            writeBS(typeCode)
            writeRawIntLE(handleBitOffset.toInt())
            writeData(this)
            writeHandles?.invoke(this)
        }
        val rawBody = combined.toByteArray()
        val crc = dwgCrc16(rawBody)

        val msWriter = DwgBitWriter().apply { writeMS(rawBody.size) }.toByteArray()
        val out = ByteArrayOutputStream(msWriter.size + rawBody.size + 2)
        out.write(msWriter)
        out.write(rawBody)
        out.write(crc and 0xFF)
        out.write((crc ushr 8) and 0xFF)
        return out.toByteArray()
    }

    private fun encodeLayerObject(handle: Long, layer: CadLayer): ByteArray {
        var flags = 0
        if (layer.isFrozen) flags = flags or 1
        if (!layer.isOn) flags = flags or 2
        if (layer.isLocked) flags = flags or 8
        return buildObjectFrame(
            typeCode = 51,
            writeData = { w ->
                w.writeHandle(0, handle)
                w.writeBS(0) // eed
                w.writeBL(0) // numReactors
                w.writeTV(layer.name)
                w.writeBit(0) // 64-flag
                w.writeBS(0) // xref index
                w.writeBit(0) // xdep
                w.writeBS(flags)
                w.writeBS(layer.aciColor.coerceIn(1, 255))
            }
        )
    }

    private fun encodeBlockHeaderObject(handle: Long, name: String): ByteArray {
        return buildObjectFrame(
            typeCode = 49,
            writeData = { w ->
                w.writeHandle(0, handle)
                w.writeBS(0)
                w.writeBL(0)
                w.writeTV(name)
            }
        )
    }

    private fun encodeBlockBeginObject(
        handle: Long,
        blockName: String,
        basePoint: Vec2,
        ownerBlockHeaderHandle: Long,
        layerHandle: Long
    ): ByteArray {
        return buildObjectFrame(
            typeCode = 4,
            writeData = { w ->
                writeCommonEntityHeader(w, handle, null, entMode = 0)
                w.writeTV(blockName)
                w.write2RD(basePoint)
            },
            writeHandles = { w ->
                w.writeHandle(0, ownerBlockHeaderHandle)
                w.writeHandle(0, 0L)
                w.writeHandle(0, layerHandle)
            }
        )
    }

    private fun encodeBlockEndObject(
        handle: Long,
        ownerBlockHeaderHandle: Long,
        layerHandle: Long
    ): ByteArray {
        return buildObjectFrame(
            typeCode = 5,
            writeData = { w ->
                writeCommonEntityHeader(w, handle, null, entMode = 0)
            },
            writeHandles = { w ->
                w.writeHandle(0, ownerBlockHeaderHandle)
                w.writeHandle(0, 0L)
                w.writeHandle(0, layerHandle)
            }
        )
    }

    private fun writeCommonEntityHeader(
        w: DwgBitWriter,
        handle: Long,
        colorArgb: Int?,
        entMode: Int = 2
    ) {
        w.writeHandle(0, handle)
        w.writeBS(0) // eedSize
        w.writeBit(0) // graphicPresent = 0
        w.writeBB(entMode) // entMode: 2 = model space, 0 = owned (e.g. inside block)
        w.writeBL(0) // numReactors
        w.writeBit(1) // nolinks = 1
        val aci = colorArgb?.let { AciColors.nearestAci(it) } ?: 256
        w.writeBS(aci)
        w.writeBD(1.0) // linetype scale
        w.writeBB(0) // ltypeFlags
        w.writeBB(0) // plotFlags
        w.writeBS(0) // invisibility
        w.writeRawByte(0) // lineweight
    }

    private fun encodeEntityFrames(
        entity: CadEntity,
        startHandle: Long,
        layerHandle: Long,
        blockHandles: Map<String, Long>,
        ownerHandle: Long? = null
    ): List<Pair<Long, ByteArray>> {
        val h = startHandle
        val entMode = if (ownerHandle != null) 0 else 2
        fun entityFrame(typeCode: Int, extraHandles: List<Long> = emptyList(), writeBody: (DwgBitWriter) -> Unit): ByteArray {
            return buildObjectFrame(
                typeCode = typeCode,
                writeData = { w ->
                    writeCommonEntityHeader(w, h, entity.colorArgb, entMode = entMode)
                    writeBody(w)
                },
                writeHandles = { w ->
                    if (ownerHandle != null) {
                        w.writeHandle(0, ownerHandle)
                    }
                    w.writeHandle(0, 0L) // xdic
                    w.writeHandle(0, layerHandle)
                    for (eh in extraHandles) {
                        w.writeHandle(0, eh)
                    }
                }
            )
        }

        return when (entity) {
            is CadLine -> listOf(
                h to entityFrame(19) { w ->
                    w.writeBit(1) // zIsZero = 1
                    w.writeRawDoubleLE(entity.start.x)
                    w.writeBB(3); w.writeRawDoubleLE(entity.end.x)
                    w.writeRawDoubleLE(entity.start.y)
                    w.writeBB(3); w.writeRawDoubleLE(entity.end.y)
                }
            )
            is CadCircle -> listOf(
                h to entityFrame(18) { w ->
                    w.write3BD(entity.center.x, entity.center.y)
                    w.writeBD(entity.radius.coerceAtLeast(1e-4))
                }
            )
            is CadArc -> listOf(
                h to entityFrame(17) { w ->
                    w.write3BD(entity.center.x, entity.center.y)
                    w.writeBD(entity.radius.coerceAtLeast(1e-4))
                    w.writeBit(1) // BT = 0
                    w.writeBit(1) // BE = (0,0,1)
                    w.writeBD(Math.toRadians(entity.startAngleDeg))
                    w.writeBD(Math.toRadians(entity.endAngleDeg))
                }
            )
            is CadPolyline -> {
                if (entity.points.size < 2) emptyList() else listOf(
                    h to entityFrame(77) { w ->
                        w.writeBS(if (entity.isClosed) 512 else 0)
                        w.writeBL(entity.points.size)
                        w.write2RD(entity.points[0])
                        for (i in 1 until entity.points.size) {
                            w.writeBB(3); w.writeRawDoubleLE(entity.points[i].x)
                            w.writeBB(3); w.writeRawDoubleLE(entity.points[i].y)
                        }
                    }
                )
            }
            is CadPoint -> listOf(
                h to entityFrame(27) { w ->
                    w.write3BD(entity.position.x, entity.position.y)
                }
            )
            is CadRay -> listOf(
                h to entityFrame(40) { w ->
                    w.write3BD(entity.origin.x, entity.origin.y)
                    w.write3BD(entity.direction.x, entity.direction.y)
                }
            )
            is CadXLine -> listOf(
                h to entityFrame(41) { w ->
                    w.write3BD(entity.origin.x, entity.origin.y)
                    w.write3BD(entity.direction.x, entity.direction.y)
                }
            )
            is CadEllipse -> listOf(
                h to entityFrame(35) { w ->
                    w.write3BD(entity.center.x, entity.center.y)
                    w.write3BD(entity.majorAxisEndOffset.x, entity.majorAxisEndOffset.y)
                    w.write3BD(0.0, 0.0, 1.0)
                    w.writeBD(entity.minorToMajorRatio.coerceIn(0.05, 1.0))
                    w.writeBD(entity.startParamRad)
                    w.writeBD(entity.endParamRad)
                }
            )
            is CadSpline -> {
                if (entity.controlPoints.size < 2) emptyList() else listOf(
                    h to entityFrame(36) { w ->
                        w.writeBL(1) // scenario 1
                        w.writeBL(entity.degree.coerceIn(1, 5))
                        w.writeBit(0) // rational
                        w.writeBit(if (entity.isClosed) 1 else 0)
                        w.writeBit(0) // periodic
                        w.writeBD(1e-10)
                        w.writeBD(1e-10)
                        w.writeBL(0) // numKnots = 0
                        w.writeBL(entity.controlPoints.size)
                        w.writeBit(0) // weighted = 0
                        for (pt in entity.controlPoints) {
                            w.write3BD(pt.x, pt.y)
                        }
                    }
                )
            }
            is CadText -> if (entity.isMultiline) {
                listOf(
                    h to entityFrame(44) { w ->
                        w.write3BD(entity.position.x, entity.position.y)
                        w.write3BD(0.0, 0.0, 1.0) // extrusion
                        val rad = Math.toRadians(entity.rotationDeg)
                        w.write3BD(kotlin.math.cos(rad), kotlin.math.sin(rad), 0.0)
                        w.writeBD(0.0) // rectWidth
                        w.writeBD(entity.height.coerceAtLeast(0.5))
                        w.writeBS(1) // attachment
                        w.writeBS(1) // flowDir
                        w.writeBD(0.0)
                        w.writeBD(0.0)
                        w.writeTV(entity.text.replace("\n", "\\P"))
                    }
                )
            } else {
                listOf(
                    h to entityFrame(1) { w ->
                        w.writeRawByte(2) // dataFlags: bit 1 set => align pt omitted
                        w.write2RD(entity.position)
                        w.writeBit(1) // BE = (0,0,1)
                        w.writeBit(1) // BT = 0
                        w.writeRawDoubleLE(0.0) // oblique
                        w.writeRawDoubleLE(Math.toRadians(entity.rotationDeg))
                        w.writeRawDoubleLE(entity.height.coerceAtLeast(0.5))
                        w.writeRawDoubleLE(1.0) // width factor
                        w.writeTV(entity.text)
                    }
                )
            }
            is CadBlockReference -> {
                val blkH = blockHandles[entity.blockName] ?: 0L
                listOf(
                    h to entityFrame(7, extraHandles = if (blkH > 0L) listOf(blkH) else emptyList()) { w ->
                        w.write3BD(entity.insertionPoint.x, entity.insertionPoint.y)
                        w.writeBB(0)
                        w.writeRawDoubleLE(entity.scaleX)
                        w.writeBB(3); w.writeRawDoubleLE(entity.scaleY)
                        w.writeBB(3); w.writeRawDoubleLE(1.0)
                        w.writeBD(Math.toRadians(entity.rotationDeg))
                    }
                )
            }
            is CadHatch -> {
                if (entity.boundary.size < 3) emptyList() else listOf(
                    h to entityFrame(500) { w ->
                        w.write3BD(0.0, 0.0, 0.0) // elevation
                        w.write3BD(0.0, 0.0, 1.0) // extrusion
                        w.writeTV(entity.patternName.ifBlank { if (entity.solidFill) "SOLID" else "ANSI31" })
                        w.writeBit(if (entity.solidFill) 1 else 0)
                        w.writeBit(0) // associative
                        w.writeBL(1) // numLoops
                        w.writeBL(2) // pathType = polyline
                        w.writeBit(0) // hasBulges
                        w.writeBit(1) // isClosed
                        w.writeBL(entity.boundary.size)
                        for (pt in entity.boundary) {
                            w.write2RD(pt)
                        }
                        w.writeBL(0) // numBoundaryHandles
                        w.writeBS(0) // hatchStyle
                        w.writeBS(if (entity.solidFill) 0 else 1) // patternType
                        if (!entity.solidFill) {
                            w.writeBD(Math.toRadians(entity.angleDeg))
                            w.writeBD(entity.scale.coerceAtLeast(0.05))
                            w.writeBit(0) // doubleFlag
                            w.writeBS(0) // numDefLines
                        }
                    }
                )
            }
            is CadMultiline -> {
                if (entity.points.size < 2) emptyList() else listOf(
                    h to entityFrame(501) { w ->
                        w.writeBD(entity.width.coerceAtLeast(0.5))
                        w.writeRawByte(1) // justification = zero/center
                        w.write3BD(entity.points[0].x, entity.points[0].y)
                        w.write3BD(0.0, 0.0, 1.0) // extrusion
                        w.writeBS(if (entity.isClosed) 3 else 1) // openClosed flags
                        w.writeRawByte(2) // linesInStyle
                        w.writeBS(entity.points.size)
                        for (pt in entity.points) {
                            w.write3BD(pt.x, pt.y)
                            w.write3BD(0.0, 1.0)
                            w.write3BD(1.0, 0.0)
                            w.writeBS(0) // numSegParams
                        }
                    }
                )
            }
            is CadDimension -> {
                val typeCode = when (entity.dimType) {
                    DimensionType.ALIGNED -> 22
                    DimensionType.ANGULAR -> 23
                    DimensionType.DIAMETER -> 24
                    DimensionType.RADIUS -> 25
                    else -> 21
                }
                val flags = when (entity.dimType) {
                    DimensionType.ALIGNED -> 1
                    DimensionType.ANGULAR -> 2
                    DimensionType.DIAMETER -> 3
                    DimensionType.RADIUS -> 4
                    DimensionType.ORDINATE -> 6
                    else -> 0
                }
                val label = entity.textOverride?.takeIf { it.isNotBlank() } ?: ""
                val textPos = Vec2((entity.p1.x + entity.p2.x) * 0.5, (entity.p1.y + entity.p2.y) * 0.5)
                listOf(
                    h to entityFrame(typeCode) { w ->
                        w.write3BD(0.0, 0.0, 1.0) // extrusion
                        w.write2RD(textPos) // textMidpt
                        w.writeBD(0.0) // elevation
                        w.writeRawByte(flags) // flags
                        w.writeTV(label) // userText
                        w.writeBD(0.0) // textRot
                        w.writeBD(0.0) // horizDir
                        w.write3BD(1.0, 1.0, 1.0) // insScale
                        w.writeBD(0.0) // insRot
                        w.writeBit(1) // 71 attachment / flip
                        w.write3BD(entity.dimLinePoint.x, entity.dimLinePoint.y) // 10 defPt
                        w.write3BD(entity.p1.x, entity.p1.y) // 13 pt1
                        w.write3BD(entity.p2.x, entity.p2.y) // 14 pt2
                        val p3 = entity.p3 ?: entity.p1
                        w.write3BD(p3.x, p3.y) // 15 / p3 for angular or radius/diameter
                    }
                )
            }
        }
    }

    private fun buildHandlesSection(entries: List<Pair<Long, Long>>): ByteArray {
        val sorted = entries.sortedBy { it.first }
        val out = ByteArrayOutputStream()
        var chunk = ByteArrayOutputStream()
        var lastH = 0L
        var lastO = 0L

        fun flushChunk() {
            val body = chunk.toByteArray()
            if (body.isEmpty()) return
            val blockSize = body.size + 2
            val sizeBe = byteArrayOf(((blockSize ushr 8) and 0xFF).toByte(), (blockSize and 0xFF).toByte())
            val crc = dwgCrc16(sizeBe + body)
            out.write(sizeBe)
            out.write(body)
            out.write((crc ushr 8) and 0xFF)
            out.write(crc and 0xFF)
            chunk = ByteArrayOutputStream()
            lastH = 0L
            lastO = 0L
        }

        for ((h, o) in sorted) {
            if (chunk.size() > 1980) {
                flushChunk()
            }
            writeUmc(chunk, h - lastH)
            writeMc(chunk, o - lastO)
            lastH = h
            lastO = o
        }
        flushChunk()

        // End of handles block: blockSize = 2 + 2-byte CRC
        val endSizeBe = byteArrayOf(0x00, 0x02)
        val endCrc = dwgCrc16(endSizeBe)
        out.write(endSizeBe)
        out.write((endCrc ushr 8) and 0xFF)
        out.write(endCrc and 0xFF)
        return out.toByteArray()
    }

    private fun writeUmc(out: ByteArrayOutputStream, value: Long) {
        var v = value.coerceAtLeast(0L)
        do {
            var b = (v and 0x7FL).toInt()
            v = v ushr 7
            if (v > 0L) b = b or 0x80
            out.write(b)
        } while (v > 0L)
    }

    private fun writeMc(out: ByteArrayOutputStream, value: Long) {
        val negative = value < 0L
        var v = if (negative) -value else value
        while (v >= 0x40L) {
            out.write(((v and 0x7FL).toInt()) or 0x80)
            v = v ushr 7
        }
        var last = (v and 0x3FL).toInt()
        if (negative) last = last or 0x40
        out.write(last)
    }

    private fun dwgCrc16(data: ByteArray, offset: Int = 0, length: Int = data.size - offset, seed: Int = 0xC0C1): Int {
        var crc = seed and 0xFFFF
        for (i in offset until (offset + length)) {
            crc = crc xor (data[i].toInt() and 0xFF)
            for (bit in 0 until 8) {
                crc = if ((crc and 1) != 0) (crc ushr 1) xor 0xA001 else (crc ushr 1)
            }
        }
        return crc and 0xFFFF
    }
}
