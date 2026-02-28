package es.ua.eps.opengles

class Scene {
    val camera: Camera = Camera()

    private val models = mutableListOf<Model>()
    private val pendingUploads = mutableListOf<Model>()

    var gameLoop: ((Float) -> Unit)? = null

    var rootModel: Model? = null    // rotar-lo afecta tots els fills
    var childModel: Model? = null   // Model fill independent (cavall): pot girar per separat

    fun addModel(model: Model) {
        synchronized(this) {
            models += model
            pendingUploads += model
        }
    }

    fun getModels(): List<Model> = models

    fun queueUpload(model: Model) {
        synchronized(this) { if (!pendingUploads.contains(model)) pendingUploads += model }
    }

    fun consumePendingUploads(): List<Model> {
        synchronized(this) {
            val copy = pendingUploads.toList()
            pendingUploads.clear()
            return copy
        }
    }
}
