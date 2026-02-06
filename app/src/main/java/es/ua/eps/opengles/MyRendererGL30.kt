package es.ua.eps.opengles

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

class MyRendererGL30(
    private val scene: Scene
) : GLSurfaceView.Renderer {

    private var programId = 0
    private var mvpLocation = 0
    private var glReady = false
    private var lastFrameNanos: Long = 0

    private val mvpMatrix = FloatArray(16)

    override fun onSurfaceCreated(glUnused: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(0f, 0f, 0f, 1f)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)

        programId = buildProgram()
        scene.getModels().forEach { it.resetHandles() }
        glReady = true
        lastFrameNanos = System.nanoTime()
    }

    override fun onSurfaceChanged(glUnused: GL10?, width: Int, height: Int) {
        GLES30.glViewport(0, 0, width, height)
        scene.camera.updateViewport(width, height)
    }

    override fun onDrawFrame(glUnused: GL10?) {
        val now = System.nanoTime()
        val deltaTime = if (lastFrameNanos != 0L) (now - lastFrameNanos) / 1_000_000_000f else 0f
        lastFrameNanos = now

        scene.gameLoop?.invoke(deltaTime)
        uploadPending()

        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glUseProgram(programId)

        val vp = scene.camera.viewProjectionMatrix()

        scene.getModels().forEach { model ->
            ensureBuffers(model)
            Matrix.multiplyMM(mvpMatrix, 0, vp, 0, model.modelMatrix(), 0)
            GLES30.glUniformMatrix4fv(mvpLocation, 1, false, mvpMatrix, 0)
            GLES30.glBindVertexArray(model.vao)

            val indices = model.indexCount
            if (indices != null) {
                GLES30.glDrawElements(GLES30.GL_TRIANGLES, indices, GLES30.GL_UNSIGNED_INT, 0)
            } else {
                GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, model.vertexCount)
            }
        }
        GLES30.glBindVertexArray(0)
    }

    private fun uploadPending() {
        if (!glReady) return

        val pending = scene.consumePendingUploads()
        pending.forEach { ensureBuffers(it) }
    }

    private fun ensureBuffers(model: Model) {
        if (!glReady) return
        if (model.vao != 0) return

        val vao = IntArray(1)
        val vbo = IntArray(1)
        val ebo = IntArray(1)

        GLES30.glGenVertexArrays(1, vao, 0)
        GLES30.glGenBuffers(1, vbo, 0)

        GLES30.glBindVertexArray(vao[0])
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo[0])

        val vertexBuffer = java.nio.ByteBuffer
            .allocateDirect(model.vertices.size * Float.SIZE_BYTES)
            .order(java.nio.ByteOrder.nativeOrder())
            .asFloatBuffer()
        vertexBuffer.put(model.vertices).position(0)

        GLES30.glBufferData(
            GLES30.GL_ARRAY_BUFFER,
            model.vertices.size * Float.SIZE_BYTES,
            vertexBuffer,
            GLES30.GL_STATIC_DRAW
        )

        val stride = Model.FLOATS_PER_VERTEX * Float.SIZE_BYTES

        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)

        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 3 * Float.SIZE_BYTES)

        val indices = model.indices
        val indexCount = indices?.size
        val eboId: Int? = if (indices != null) {
            GLES30.glGenBuffers(1, ebo, 0)
            GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ebo[0])
            val indexBuffer = java.nio.ByteBuffer
                .allocateDirect(indices.size * Int.SIZE_BYTES)
                .order(java.nio.ByteOrder.nativeOrder())
                .asIntBuffer()
            indexBuffer.put(indices).position(0)
            GLES30.glBufferData(
                GLES30.GL_ELEMENT_ARRAY_BUFFER,
                indices.size * Int.SIZE_BYTES,
                indexBuffer,
                GLES30.GL_STATIC_DRAW
            )
            ebo[0]
        } else null

        GLES30.glBindVertexArray(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)

        model.vao = vao[0]
        model.vbo = vbo[0]
        model.ebo = eboId
        model.vertexCount = model.vertices.size / Model.FLOATS_PER_VERTEX
        model.indexCount = indexCount
    }

    fun release() {
        if (!glReady) return

        scene.getModels().forEach { model ->
            if (model.vao != 0) GLES30.glDeleteVertexArrays(1, intArrayOf(model.vao), 0)
            if (model.vbo != 0) GLES30.glDeleteBuffers(1, intArrayOf(model.vbo), 0)
            model.ebo?.let { GLES30.glDeleteBuffers(1, intArrayOf(it), 0) }
            model.resetHandles()
        }
        if (programId != 0) {
            GLES30.glDeleteProgram(programId)
            programId = 0
        }
        glReady = false
    }

    private fun buildProgram(): Int {
        val vertexShader = compileShader(GLES30.GL_VERTEX_SHADER, VERTEX_SHADER_CODE)
        val fragmentShader = compileShader(GLES30.GL_FRAGMENT_SHADER, FRAGMENT_SHADER_CODE)

        val program = GLES30.glCreateProgram()
        if (program == 0) error("Could not create GL program")

        GLES30.glAttachShader(program, vertexShader)
        GLES30.glAttachShader(program, fragmentShader)
        GLES30.glLinkProgram(program)

        val linkStatus = IntArray(1)
        GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, linkStatus, 0)
        if (linkStatus[0] == 0) {
            val info = GLES30.glGetProgramInfoLog(program)
            GLES30.glDeleteProgram(program)
            error("Program link failed: $info")
        }

        GLES30.glDeleteShader(vertexShader)
        GLES30.glDeleteShader(fragmentShader)

        mvpLocation = GLES30.glGetUniformLocation(program, "uMVP")
        if (mvpLocation == -1) error("Could not find uniform uMVP")

        return program
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES30.glCreateShader(type)
        if (shader == 0) error("Could not create shader ($type)")

        GLES30.glShaderSource(shader, source)
        GLES30.glCompileShader(shader)

        val compiled = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            val info = GLES30.glGetShaderInfoLog(shader)
            GLES30.glDeleteShader(shader)
            error("Shader compile failed ($type): $info")
        }
        return shader
    }

    companion object {
        private const val VERTEX_SHADER_CODE =
            """#version 300 es

                layout (location = 0) in vec3 aPosition;
                layout (location = 1) in vec3 aColor;

                uniform mat4 uMVP;

                out vec3 vColor;

                void main() {
                    gl_Position = uMVP * vec4(aPosition, 1.0);
                    vColor = aColor;
                }
            """

        private const val FRAGMENT_SHADER_CODE =
            """#version 300 es
                precision mediump float;

                in vec3 vColor;

                out vec4 fragColor;

                void main() {
                    fragColor = vec4(vColor, 1.0);
                }
            """
    }
}
