package es.ua.eps.opengles

import android.content.Context
import android.opengl.GLSurfaceView
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector

class MyGLSurfaceView(context: Context, attrs: android.util.AttributeSet? = null) : GLSurfaceView(context, attrs) {

    // La scene s'assigna des de fora (des de MainActivity) després de crear la vista
    var scene: Scene? = null

    // Posició anterior del dit per calcular el delta
    private var previousX = 0f
    private var previousY = 0f

    // Flag per desactivar la rotació mentre fem pinch (evita que roti i faci zoom alhora)
    private var isScaling = false

    // Factor de sensibilitat de rotació (graus per píxel arrossegat)
    private val rotationSensitivity = 0.3f

    // ── ScaleGestureDetector: gestiona el pinch-to-zoom ──────────────────────
    // Android calcula automàticament el scaleFactor entre frames de toc
    private val scaleDetector = ScaleGestureDetector(context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {

            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                isScaling = true   // desactivem la rotació mentre fem pinch
                return true
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val s = scene ?: return true
                // scaleFactor > 1 → dits s'allunyen → zoom in → acostem la càmera
                // scaleFactor < 1 → dits s'acosten  → zoom out → allunyem la càmera
                // (2 - scaleFactor) inverteix la relació: si scaleFactor=1.1, multipliquem per 0.9
                queueEvent {
                    s.camera.eyeZ *= (2f - detector.scaleFactor)
                    // Limitam el zoom per evitar que la càmera travesse el model o s'alluny infinitament
                    s.camera.eyeZ = s.camera.eyeZ.coerceIn(2f, 50f)
                }
                return true
            }

            override fun onScaleEnd(detector: ScaleGestureDetector) {
                isScaling = false  // reactivem la rotació
            }
        })

    // ── onTouchEvent: punt d'entrada de tots els events de toc ───────────────
    override fun onTouchEvent(event: MotionEvent): Boolean {
        // Sempre passem l'event al ScaleGestureDetector primer
        scaleDetector.onTouchEvent(event)

        // La rotació manual s'aplica només amb un dit i si no estem fent pinch
        if (!isScaling && event.pointerCount == 1) {
            val x = event.x
            val y = event.y

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    // Guardem la posició inicial del dit
                    previousX = x
                    previousY = y
                }

                MotionEvent.ACTION_MOVE -> {
                    // Delta = diferència entre posició actual i anterior
                    val dx = x - previousX
                    val dy = y - previousY

                    val s = scene
                    if (s != null) {
                        // queueEvent: envia el canvi al GL thread de forma segura
                        // dy → rotació en X (arrossegar amunt/avall inclina el model)
                        // dx → rotació en Y (arrossegar esquerra/dreta gira el model)
                        queueEvent {
                            s.rootModel?.rotateDegrees(
                                dy * rotationSensitivity,
                                dx * rotationSensitivity,
                                0f
                            )
                        }
                    }
                    previousX = x
                    previousY = y
                }

                MotionEvent.ACTION_UP,
                MotionEvent.ACTION_CANCEL -> {
                    // Resetejem per evitar salts en el pròxim toc
                    previousX = 0f
                    previousY = 0f
                }
            }
        }

        // true = hem consumit l'event (necessari per continuar rebent ACTION_MOVE)
        return true
    }
}