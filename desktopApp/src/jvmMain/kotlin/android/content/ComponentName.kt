package android.content

open class ComponentName(private val packageName: String = "", private val className: String = "") {
    constructor(context: Context?, cls: Class<*>?) : this(
        context?.packageName ?: "",
        cls?.name ?: "",
    )

    fun getPackageName(): String = packageName
    fun getClassName(): String = className
    override fun toString(): String = "$packageName/$className"
}

open class Intent {
    private var action: String? = null
    private var data: android.net.Uri? = null
    private var packageName: String? = null
    private var component: ComponentName? = null

    constructor()
    constructor(action: String?) { this.action = action }
    constructor(action: String?, uri: android.net.Uri?) {
        this.action = action
        this.data = uri
    }

    fun getAction(): String? = action
    fun setAction(action: String?) { this.action = action }
    fun getData(): android.net.Uri? = data
    fun setData(uri: android.net.Uri?) { this.data = uri }
    fun setPackage(packageName: String?) { this.packageName = packageName }
    fun getPackage(): String? = packageName
    fun setComponent(component: ComponentName?) { this.component = component }
    fun getComponent(): ComponentName? = component
    fun addFlags(flags: Int): Intent = this
}
