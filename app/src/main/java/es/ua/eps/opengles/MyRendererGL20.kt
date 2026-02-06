package es.ua.eps.opengles

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

class MyRendererGL20(
    private val scene: Scene
) : GLSurfaceView.Renderer {

    private var programId = 0
    private var mvpLocation = 0
    private var glReady = false
    private var lastFrameNanos: Long = 0

    private val mvpMatrix = FloatArray(16)

    override fun onSurfaceCreated(glUnused: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glCullFace(GLES20.GL_BACK)

        programId = buildProgram()
        scene.getModels().forEach { it.resetHandles() }
        glReady = true
        lastFrameNanos = System.nanoTime()
    }

    override fun onSurfaceChanged(glUnused: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        scene.camera.updateViewport(width, height)
    }

    override fun onDrawFrame(glUnused: GL10?) {
        val now = System.nanoTime()
        val deltaTime = if (lastFrameNanos != 0L) (now - lastFrameNanos) / 1_000_000_000f else 0f
        lastFrameNanos = now

        scene.gameLoop?.invoke(deltaTime)
        uploadPending()

        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glUseProgram(programId)

        val vp = scene.camera.viewProjectionMatrix()

        scene.getModels().forEach { model ->
            ensureBuffers(model)
            Matrix.multiplyMM(mvpMatrix, 0, vp, 0, model.modelMatrix(), 0)
            GLES20.glUniformMatrix4fv(mvpLocation, 1, false, mvpMatrix, 0)

            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, model.vbo)
            if (model.indices != null && model.ebo != null) {
                GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, model.ebo!!)
            }

            val stride = Model.FLOATS_PER_VERTEX * Float.SIZE_BYTES
            GLES20.glEnableVertexAttribArray(0)
            GLES20.glVertexAttribPointer(0, 3, GLES20.GL_FLOAT, false, stride, 0)
            GLES20.glEnableVertexAttribArray(1)
            GLES20.glVertexAttribPointer(1, 3, GLES20.GL_FLOAT, false, stride, 3 * Float.SIZE_BYTES)

            val indices = model.indexCount
            if (indices != null && model.ebo != null) {
                GLES20.glDrawElements(GLES20.GL_TRIANGLES, indices, GLES20.GL_UNSIGNED_INT, 0)
            } else {
                GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, model.vertexCount)
            }
        }

        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
    }

    private fun uploadPending() {
        if (!glReady) return

        val pending = scene.consumePendingUploads()
        pending.forEach { ensureBuffers(it) }
    }

    private fun ensureBuffers(model: Model) {
        if (!glReady) return
        if (model.vbo != 0) return // For GL20 we rely only on buffers (no VAO)

        val vbo = IntArray(1)
        val ebo = IntArray(1)

        GLES20.glGenBuffers(1, vbo, 0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo[0])

        val vertexBuffer = java.nio.ByteBuffer
            .allocateDirect(model.vertices.size * Float.SIZE_BYTES)
            .order(java.nio.ByteOrder.nativeOrder())
            .asFloatBuffer()
        vertexBuffer.put(model.vertices).position(0)

        GLES20.glBufferData(
            GLES20.GL_ARRAY_BUFFER,
            model.vertices.size * Float.SIZE_BYTES,
            vertexBuffer,
            GLES20.GL_STATIC_DRAW
        )

        val indices = model.indices
        val indexCount = indices?.size
        val eboId: Int? = if (indices != null) {
            GLES20.glGenBuffers(1, ebo, 0)
            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ebo[0])
            val indexBuffer = java.nio.ByteBuffer
                .allocateDirect(indices.size * Int.SIZE_BYTES)
                .order(java.nio.ByteOrder.nativeOrder())
                .asIntBuffer()
            indexBuffer.put(indices).position(0)
            GLES20.glBufferData(
                GLES20.GL_ELEMENT_ARRAY_BUFFER,
                indices.size * Int.SIZE_BYTES,
                indexBuffer,
                GLES20.GL_STATIC_DRAW
            )
            ebo[0]
        } else null

        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)

        model.vbo = vbo[0]
        model.ebo = eboId
        model.vertexCount = model.vertices.size / Model.FLOATS_PER_VERTEX
        model.indexCount = indexCount
    }

    fun release() {
        if (!glReady) return

        scene.getModels().forEach { model ->
            if (model.vbo != 0) GLES20.glDeleteBuffers(1, intArrayOf(model.vbo), 0)
            model.ebo?.let { GLES20.glDeleteBuffers(1, intArrayOf(it), 0) }
            model.resetHandles()
        }
        if (programId != 0) {
            GLES20.glDeleteProgram(programId)
            programId = 0
        }
        glReady = false
    }

    private fun buildProgram(): Int {
        val vertexShader = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER_CODE)
        val fragmentShader = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER_CODE)

        val program = GLES20.glCreateProgram()
        if (program == 0) error("Could not create GL program")

        GLES20.glAttachShader(program, vertexShader)
        GLES20.glAttachShader(program, fragmentShader)
        GLES20.glBindAttribLocation(program, 0, "aPosition")
        GLES20.glBindAttribLocation(program, 1, "aColor")
        GLES20.glLinkProgram(program)

        val linkStatus = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linkStatus, 0)
        if (linkStatus[0] == 0) {
            val info = GLES20.glGetProgramInfoLog(program)
            GLES20.glDeleteProgram(program)
            error("Program link failed: $info")
        }

        GLES20.glDeleteShader(vertexShader)
        GLES20.glDeleteShader(fragmentShader)

        mvpLocation = GLES20.glGetUniformLocation(program, "uMVP")
        if (mvpLocation == -1) error("Could not find uniform uMVP")

        return program
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        if (shader == 0) error("Could not create shader ($type)")

        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)

        val compiled = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            val info = GLES20.glGetShaderInfoLog(shader)
            GLES20.glDeleteShader(shader)
            error("Shader compile failed ($type): $info")
        }
        return shader
    }

    companion object {
        private const val VERTEX_SHADER_CODE =
            """#version 100
                
               attribute vec3 aPosition;
               attribute vec3 aColor;
               
               uniform mat4 uMVP;
               
               varying vec3 vColor;
               
               void main() {   
                   gl_Position = uMVP * vec4(aPosition, 1.0);
                   vColor = aColor;
               }
            """

        private const val FRAGMENT_SHADER_CODE =
            """#version 100
                
                precision mediump float;
                
                varying vec3 vColor;
                
                void main() {
                    gl_FragColor = vec4(vColor, 1.0);
                }
            """
    }
}
