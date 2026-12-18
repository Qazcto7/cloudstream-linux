package android.text

interface Editable : CharSequence, Appendable

interface TextWatcher {
    fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
    fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
    fun afterTextChanged(s: Editable?) = Unit
}
