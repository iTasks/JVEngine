package com.jvengine.toys.domain

data class Logo(
    val file: String,
    val widthMm: Double,
    val heightMm: Double,
    val partId: String? = null,
) {
    init {
        require(FILE_NAME.matches(file)) { "Logo file name must be letters, digits, '.', '_' or '-': $file" }
        require(widthMm > 0 && heightMm > 0) { "Logo size must be positive" }
    }

    companion object {
        private val FILE_NAME = Regex("[A-Za-z0-9][A-Za-z0-9._-]*")
    }
}
