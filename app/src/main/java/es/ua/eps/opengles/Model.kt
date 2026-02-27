package es.ua.eps.opengles

import android.opengl.Matrix

class Model(
    val vertices: FloatArray,
    val indices: IntArray? = null
) {
    val position = floatArrayOf(0f, 0f, 0f)
    val rotationDeg = floatArrayOf(0f, 0f, 0f)
    val scale = floatArrayOf(1f, 1f, 1f)

    private val modelMatrix = FloatArray(16)

    // GL handles
    var vao: Int = 0
    var vbo: Int = 0
    var ebo: Int? = null
    var vertexCount: Int = vertices.size / 6
    var indexCount: Int? = indices?.size
    var textureId: Int = 0
    var texturePath: String = ""
    // Cavall fill de pilota
    var parent: Model? = null
    // Model arrel de la jerarquia: rotar-lo afecta tots els fills
    var rootModel: Model? = null

    fun modelMatrix(): FloatArray {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, position[0], position[1], position[2])
        Matrix.rotateM(modelMatrix, 0, rotationDeg[0], 1f, 0f, 0f)
        Matrix.rotateM(modelMatrix, 0, rotationDeg[1], 0f, 1f, 0f)
        Matrix.rotateM(modelMatrix, 0, rotationDeg[2], 0f, 0f, 1f)
        Matrix.scaleM(modelMatrix, 0, scale[0], scale[1], scale[2])
        return modelMatrix
    }

    fun worldMatrix(): FloatArray {
        val local = modelMatrix()
        val p = parent ?: return local
        val result = FloatArray(16)
        Matrix.multiplyMM(result, 0, p.worldMatrix(), 0, local, 0)
        return result
    }

    fun setPosition(x: Float, y: Float, z: Float = 0f) { position[0] = x; position[1] = y; position[2] = z }
    fun translate(dx: Float, dy: Float, dz: Float = 0f) { position[0] += dx; position[1] += dy; position[2] += dz }

    fun setRotationDegrees(x: Float, y: Float, z: Float) { rotationDeg[0] = x; rotationDeg[1] = y; rotationDeg[2] = z }
    fun rotateDegrees(dx: Float, dy: Float, dz: Float) { rotationDeg[0] += dx; rotationDeg[1] += dy; rotationDeg[2] += dz }

    fun setScale(x: Float, y: Float, z: Float = 1f) { scale[0] = x; scale[1] = y; scale[2] = z }
    fun scaleAdd(dx: Float, dy: Float, dz: Float = 0f) { scale[0] += dx; scale[1] += dy; scale[2] += dz }

    fun resetHandles() {
        vao = 0
        vbo = 0
        ebo = null
        vertexCount = vertices.size / FLOATS_PER_VERTEX
        indexCount = indices?.size
    }

    companion object {
        const val FLOATS_PER_VERTEX = 8 //era 6
    }
}
