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
                val factor = detector.scaleFactor
                queueEvent {
                    // Dividim per scaleFactor: si dits s'allunyen (>1), eyeZ decreix
                    s.camera.eyeZ /= (factor)
                    // Limitam el zoom per evitar que la càmera travesse el model o s'alluny infinitament
                    s.camera.eyeZ = s.camera.eyeZ.coerceIn(2f, 50f)
                }
                return true
            }

            override fun onScaleEnd(detector: ScaleGestureDetector) {
                isScaling = false  // reactivem la rotacióç
                // Resetejem previousX/Y per evitar salt de rotació quan l'usuari torna a un sol dit després del pinch
                previousX = 0f
                previousY = 0f
            }
        })

    // ── onTouchEvent: punt d'entrada de tots els events de toc ───────────────
    override fun onTouchEvent(event: MotionEvent): Boolean {
        // Sempre passem l'event al ScaleGestureDetector primer
        scaleDetector.onTouchEvent(event)

        val screenWidth = width.toFloat()
        val zoneWidth   = screenWidth / 4f  // cada zona lateral ocupa 1/4 de la pantalla



        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                // 1r dit: Guardem la posició inicial del dit
                previousX = event.x
                previousY = event.y
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                // 2n dit: comencem pinch, resetegem posicions per evitar salt
                previousX = 0f
                previousY = 0f
            }

            MotionEvent.ACTION_MOVE -> {
                // La rotació manual s'aplica NOMÉS amb 1 dit i si no estem fent pinch
                if (!isScaling && event.pointerCount == 1) {
                    val x = event.x
                    val y = event.y
                    // Delta = diferència entre posició actual i anterior
                    val dx = x - previousX
                    val dy = y - previousY

                    // Evitem salts quan previousX/Y son 0 (just després d'un pinch)
                    if (previousX != 0f || previousY != 0f) {
                        val inLeftZone   = x < zoneWidth
                        val inRightZone  = x > screenWidth - zoneWidth
                        val inCenterZone = !inLeftZone && !inRightZone

                        val s = scene

                        if (s != null) {
                        // queueEvent: envia el canvi al GL thread de forma segura
                        // dy → rotació en X (arrossegar amunt/avall inclina el model)
                        // dx → rotació en Y (arrossegar esquerra/dreta gira el model)
    //                        queueEvent {
    //                            s.rootModel?.rotateDegrees(
    //                                dy * rotationSensitivity,
    //                                dx * rotationSensitivity,
    //                                0f
    //                            )
    //                        }
                            when {
                                // Zona esquerra: girar el cavall a l'esquerra
                                inLeftZone -> queueEvent {
                                    s.childModel?.rotateDegrees(0f, -60f * rotationSensitivity, 0f)
                                }
                                // Zona dreta: girar el cavall a la dreta
                                inRightZone -> queueEvent {
                                    s.childModel?.rotateDegrees(0f, 60f * rotationSensitivity, 0f)
                                }
                                // Zona central: rotació global del conjunt
                                inCenterZone -> queueEvent {
                                    s.rootModel?.rotateDegrees(
                                        dy * rotationSensitivity,
                                        dx * rotationSensitivity,
                                        0f
                                    )
                                }
                            }
                        }
                    }
                    previousX = event.x
                    previousY = event.y
                }
            }

            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL -> {
                // Resetejem per evitar salts en el pròxim toc
                previousX = 0f
                previousY = 0f
                // performClick() és necessari per accessibilitat (elimina el warning)
                performClick()
            }
        }

        // true = hem consumit l'event (necessari per continuar rebent ACTION_MOVE)
        return true
    }

    // Necessari per accessibilitat quan sobreescrius onTouchEvent
    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}