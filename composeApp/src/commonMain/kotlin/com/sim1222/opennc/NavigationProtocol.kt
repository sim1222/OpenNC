package com.sim1222.opennc

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * ドキュメント Section 4: KML Payload Structure
 * 目的地情報や地図操作情報をXML文字列に変換します。
 */
object KmlGenerator {
    private const val HEADER = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"

    data class Location(
        val latitude: Double,
        val longitude: Double,
        val name: String = "Destination"
    )

    // 目的地設定用KML (Placemark)
    fun generatePlacemark(locations: Array<Location>): String {
        return """
            $HEADER
            <kml xmlns="http://earth.google.com/kml/2.1">
                <EX_Model>001</EX_Model>
                ${
            locations.joinToString("\n") { location ->
                """
                <Placemark>
                    <EX_CopyRights>0</EX_CopyRights>
                    <EX_Replace>0</EX_Replace>
                    <Point>
                        <coordinates>${location.longitude},${location.latitude},0</coordinates>
                    </Point>
                    <name>${location.name}</name>
                </Placemark>
                """.trimIndent()
            }
        }
            </kml>
        """.trimIndent()
    }

    // 地図操作用KML (LookAt)
    fun generateLookAt(latitude: Double, longitude: Double, scale: Double = 1000.0): String {
        return """
            $HEADER
            <kml xmlns="http://earth.google.com/kml/2.1">
                <EX_Model>000</EX_Model>
                <LookAt>
                    <longitude>$longitude</longitude>
                    <latitude>$latitude</latitude>
                    <EX_Scale>$scale</EX_Scale>
                </LookAt>
            </kml>
        """.trimIndent()
    }
}

/**
 * ドキュメント Section 1: iAP2 Protocol Structure
 * ヘッダー付与、長さ計算、チェックサム計算を行います。
 */
object PacketEncoder {
    private const val START_BYTE_1: Byte = 0xFF.toByte()
    private const val START_BYTE_2: Byte = 0x5A.toByte()
    private const val HEADER_SIZE = 9
    private const val SESSION_ID: Short = 0x0001

    enum class Mode {
        RawKml, // Android/SPP用 (Section 2)
        Iap2    // iOS/MFi用 (Section 1)
    }

    fun encode(xmlPayload: String, mode: Mode): ByteArray {
        val payloadBytes = xmlPayload.encodeToByteArray()

        return when (mode) {
            Mode.RawKml -> payloadBytes // ヘッダーなし、XMLそのまま
            Mode.Iap2 -> wrapWithIap2Header(payloadBytes)
        }
    }

    private fun wrapWithIap2Header(payload: ByteArray): ByteArray {
        val totalLength = HEADER_SIZE + payload.size
        val header = ByteArray(HEADER_SIZE)

        // Offset 0-1: Start Bytes
        header[0] = START_BYTE_1
        header[1] = START_BYTE_2

        // Offset 2-3: Length (Big-Endian)
        header[2] = ((totalLength shr 8) and 0xFF).toByte()
        header[3] = (totalLength and 0xFF).toByte()

        // Offset 4-7: Control/Reserved (0x00 filler)
        header[4] = 0x00
        header[5] = 0x00
        header[6] = 0x00
        header[7] = 0x00

        // Offset 9-10 (Position 9 in 0-based index is Session ID, but doc says Offset 9 is 2 bytes?)
        // ドキュメントのテーブル修正:
        // Offset 8: Header Checksum (1 byte)
        // Offset 9: Session ID (2 bytes) -> ここはドキュメントの記載に従い Byte 9, 10 を埋めます

        // Header配列は便宜上9バイトと定義しましたが、SessionIDを含めるとヘッダー構造としては
        // チェックサム計算対象(0-8) と SessionID(9-10) に分かれます。
        // ここではパケット全体を構築してから埋めます。

        val packet = ByteArray(totalLength)

        // Header (0-7) コピー
        arraycopy(header, 0, packet, 0, 8)

        // Offset 8: Checksum calculation
        // "sum of all bytes in the header (Offset 0 to 8) modulo 256 equals 0"
        // チェックサム自体(Offset 8)を含めて合計が0になるため、
        // Checksum = (0 - Sum(Offset 0..7))
        var sum = 0
        for (i in 0..7) {
            sum += packet[i]
        }
        val checksum = (0 - sum).toByte()
        packet[8] = checksum

        // Offset 9-10: Session ID (Big-Endian assumed usually, but let's follow standard)
        packet[9] = ((SESSION_ID.toInt() shr 8) and 0xFF).toByte()
        packet[10] = (SESSION_ID.toInt() and 0xFF).toByte()

        // Offset 11+: Payload
        arraycopy(payload, 0, packet, 11, payload.size)

        return packet
    }

    // JVM/Android互換のためのarraycopyヘルパー（Kotlin Native等でSystem.arraycopyがない場合用）
    private fun arraycopy(src: ByteArray, srcPos: Int, dest: ByteArray, destPos: Int, length: Int) {
        for (i in 0 until length) {
            dest[destPos + i] = src[srcPos + i]
        }
    }
}

/**
 * 上位レベルのクライアントクラス
 * UI層からはこのクラスのメソッドを呼び出します。
 */
class NavigationClient(
    private val bluetoothService: BluetoothService,
    // プラットフォームによってデフォルトモードを変える
    private val defaultMode: PacketEncoder.Mode = PacketEncoder.Mode.RawKml
) {
    // データ受信 (必要であればパース処理を追加)
    val incomingKml: Flow<String> = bluetoothService.incomingData
        .map { it.decodeToString() } // 簡易的なデコード

    /**
     * 目的地を送信する
     */
    suspend fun sendDestination(
        name: String,
        lat: Double,
        lon: Double,
        mode: PacketEncoder.Mode = defaultMode
    ) {
        val kml = KmlGenerator.generatePlacemark(
            arrayOf(
                KmlGenerator.Location(lat, lon, name)
            )
        )
        val packet = PacketEncoder.encode(kml, mode)
        bluetoothService.send(packet)
    }

    /**
     * 地図表示位置を移動する
     */
    suspend fun moveMap(
        lat: Double,
        lon: Double,
        scale: Double = 1000.0,
        mode: PacketEncoder.Mode = defaultMode
    ) {
        val kml = KmlGenerator.generateLookAt(lat, lon, scale)
        val packet = PacketEncoder.encode(kml, mode)
        bluetoothService.send(packet)
    }
}

/**
 * DI/Factory用のヘルパー
 * commonMainで定義し、各プラットフォームで実装します
 */
expect fun createNavigationClient(bluetoothService: BluetoothService): NavigationClient