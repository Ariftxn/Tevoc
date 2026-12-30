package com.tevoc.app.storage

/** Removes path parts and characters that shared storage rejects; keeps non-Latin letters. */
fun safeFileName(name: String): String =
    name.substringAfterLast('/').replace(Regex("[\\\\:*?\"<>|\\p{Cntrl}]"), "_")
