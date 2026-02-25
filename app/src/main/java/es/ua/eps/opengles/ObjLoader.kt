package es.ua.eps.opengles

import android.content.Context

object ObjLoader {
    data class MeshData (
        val vertices: FloatArray,   // interleaved: X,Y,Z, NX,NY,NZ, U,V
        val indices: IntArray
    ) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (javaClass != other?.javaClass) return false

            other as MeshData

            if (!vertices.contentEquals(other.vertices)) return false
            if (!indices.contentEquals(other.indices)) return false

            return true
        }

        override fun hashCode(): Int {
            var result = vertices.contentHashCode()
            result = 31 * result + indices.contentHashCode()
            return result
        }
    }

    fun load(context: Context, assetPath: String): MeshData {
        val positions = mutableListOf<FloatArray>()  // cada element: [x, y, z]
        val uvs       = mutableListOf<FloatArray>()  // cada element: [u, v]
        val normals   = mutableListOf<FloatArray>()  // cada element: [nx, ny, nz]

        // Mapa: combinació "v/vt/vn" → índex al VBO final
        val indexMap  = mutableMapOf<String, Int>()
        val vertices  = mutableListOf<Float>()  // VBO final interleaved
        val indices   = mutableListOf<Int>()    // EBO final

        val lines = context.assets.open(assetPath).bufferedReader().readLines()

        for (line in lines) {
            val parts = line.trim().split("\\s+".toRegex())
            when (parts[0]) {
                "v"  -> positions.add(floatArrayOf(
                    parts[1].toFloat(), parts[2].toFloat(), parts[3].toFloat()))
                "vt" -> uvs.add(floatArrayOf(
                    parts[1].toFloat(), parts[2].toFloat()))
                "vn" -> normals.add(floatArrayOf(
                    parts[1].toFloat(), parts[2].toFloat(), parts[3].toFloat()))
                "f"  -> {
                    // Una cara pot ser triangle (3 tokens) o quad (4 tokens → triangular)
                    val faceVerts = parts.drop(1)  // ["1/1/1", "2/2/2", "3/3/3", ...]

                    // Triangular si cal (fan triangulation)

                    val tris = triangulate(faceVerts)

                    for (token in tris) {
                        val idx = indexMap.getOrPut(token) {
                            // Primera vegada que veiem aquesta combinació: afegir al VBO
                            val (pi, ti, ni) = parseToken(token)
                            val p = positions[pi]
                            val t = if (ti >= 0) uvs[ti] else floatArrayOf(0f, 0f)
                            val n = if (ni >= 0) normals[ni] else floatArrayOf(0f, 1f, 0f)
                            vertices += listOf(p[0], p[1], p[2],
                                n[0], n[1], n[2],
                                t[0], t[1])
                            (vertices.size / 8) - 1  // índex nou
                        }
                        indices.add(idx)
                    }
                }
            }
        }
        return MeshData(vertices.toFloatArray(), indices.toIntArray())
    }

    // Token pot ser "1/2/3", "1//3" (sense UV), o "1" (només posició)
    private fun parseToken(token: String): Triple<Int, Int, Int> {
        val parts = token.split("/")
        val pi = parts[0].toInt() - 1          // OBJ indexa des d'1
        val ti = if (parts.size > 1 && parts[1].isNotEmpty()) parts[1].toInt() - 1 else -1
        val ni = if (parts.size > 2 && parts[2].isNotEmpty()) parts[2].toInt() - 1 else -1
        return Triple(pi, ti, ni)
    }

    // Converteix una cara de N vèrtexs en triangles (fan)
    // [A, B, C, D] → [A,B,C, A,C,D]
    private fun triangulate(verts: List<String>): List<String> {
        val result = mutableListOf<String>()
        for (i in 1 until verts.size - 1) {
            result += verts[0]
            result += verts[i]
            result += verts[i + 1]
        }
        return result
    }
}