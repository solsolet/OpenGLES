package es.ua.eps.opengles

import android.opengl.Matrix

class Camera(
    var eyeX: Float = 0f,
    var eyeY: Float = 0f,
    var eyeZ: Float = 15f, // quan + alt = allunya la càmera
    var targetX: Float = 0f,
    var targetY: Float = 0f,
    var targetZ: Float = 0f,
    var upX: Float = 0f,
    var upY: Float = 1f,
    var upZ: Float = 0f,
    var fovY: Float = 60f,
    var near: Float = 0.1f,
    var far: Float = 50f // quan + alt = allunya la càmera
) {
    private var aspect: Float = 1f

    private val viewMatrix = FloatArray(16)
    private val projMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)

    fun updateViewport(width: Int, height: Int) {
        aspect = width.toFloat() / height.toFloat().coerceAtLeast(1f)
    }

    fun viewProjectionMatrix(): FloatArray {
        Matrix.setLookAtM(
            viewMatrix, 0,
            eyeX, eyeY, eyeZ,
            targetX, targetY, targetZ,
            upX, upY, upZ
        )
        Matrix.perspectiveM(projMatrix, 0, fovY, aspect, near, far)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)
        return vpMatrix
    }
}
