package android.content

open class ActivityNotFoundException : RuntimeException {
    constructor() : super()
    constructor(message: String?) : super(message)
}
