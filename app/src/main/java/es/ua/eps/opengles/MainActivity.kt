package es.ua.eps.opengles

import android.opengl.GLSurfaceView
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import es.ua.eps.opengles.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var glSurfaceView: GLSurfaceView
    private var renderer30: MyRendererGL30? = null
    private var renderer20: MyRendererGL20? = null

    // Toggle to use GLES 3.0 (true) or GLES 2.0 (false)
    private val useGLES30: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val scene = createScene()

        glSurfaceView = binding.glSurfaceView
        if (useGLES30) {
            glSurfaceView.setEGLContextClientVersion(3)
            // RGBA 8 bits + 24-bit depth, no stencil.
            glSurfaceView.setEGLConfigChooser(8, 8, 8, 8, 24, 0)
            renderer30 = MyRendererGL30(scene)
            glSurfaceView.setRenderer(renderer30)
        } else {
            glSurfaceView.setEGLContextClientVersion(2)
            // Default config usually includes depth; adjust chooser if needed.
            renderer20 = MyRendererGL20(scene)
            glSurfaceView.setRenderer(renderer20)
        }
        glSurfaceView.renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
    }

    private fun createScene(): Scene {
        // Centered cube (side 0.5) with per-vertex color.
        val cubeVertices = floatArrayOf(
            //  X,     Y,     Z,    R,   G,   B
            -0.25f, -0.25f, -0.25f, 0f, 0f, 0f,   // 0 black (-X -Y -Z)
             0.25f, -0.25f, -0.25f, 1f, 0f, 0f,   // 1 +X
             0.25f,  0.25f, -0.25f, 1f, 1f, 0f,   // 2 +X +Y
            -0.25f,  0.25f, -0.25f, 0f, 1f, 0f,   // 3 +Y
            -0.25f, -0.25f,  0.25f, 0f, 0f, 1f,   // 4 +Z
             0.25f, -0.25f,  0.25f, 1f, 0f, 1f,   // 5 +X +Z
             0.25f,  0.25f,  0.25f, 1f, 1f, 1f,   // 6 white (+X+Y+Z)
            -0.25f,  0.25f,  0.25f, 0f, 1f, 1f    // 7 +Y +Z
        )

        val cubeIndices = intArrayOf(
            // Back face (-Z)
            0, 2, 1, 0, 3, 2,
            // Front face (+Z)
            4, 5, 6, 4, 6, 7,
            // Left face (-X)
            0, 7, 3, 0, 4, 7,
            // Right face (+X)
            1, 2, 6, 1, 6, 5,
            // Bottom face (-Y)
            0, 1, 5, 0, 5, 4,
            // Top face (+Y)
            3, 6, 2, 3, 7, 6
        )

        val cube = Model(vertices = cubeVertices, indices = cubeIndices)

        return Scene().apply {
            addModel(cube)
            gameLoop = { dt -> cube.rotateDegrees(30f * dt, 45f * dt, 60f * dt) }
        }
    }

    override fun onResume() {
        super.onResume()
        glSurfaceView.onResume()
    }

    override fun onPause() {
        super.onPause()
        glSurfaceView.onPause()
    }

    override fun onDestroy() {
        if (::glSurfaceView.isInitialized) {
            glSurfaceView.queueEvent {
                renderer30?.release()
                renderer20?.release()
            }
        }
        super.onDestroy()
    }
}
