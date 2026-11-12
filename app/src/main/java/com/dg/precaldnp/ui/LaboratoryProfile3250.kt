package com.dg.precaldnp.ui

data class LaboratoryProfile3250(
    val name3250: String,
    val customerCode3250: String
) {
    companion object {
        /** Versiones anteriores guardaban un laboratorio "Genérico" fijo; ya no existe. */
        private const val LEGACY_GENERIC_SENTINEL3250 = "__GENERIC__"
        private const val LEGACY_GENERIC_NAME3250 = "Genérico"

        fun withoutLegacyGeneric3250(stored3250: List<LaboratoryProfile3250>): List<LaboratoryProfile3250> =
            stored3250.filterNot {
                it.name3250 == LEGACY_GENERIC_SENTINEL3250 ||
                    it.name3250.equals(LEGACY_GENERIC_NAME3250, ignoreCase = true)
            }

        /** Índice del laboratorio guardado; si ya no existe, el primero. -1 si no hay ninguno. */
        fun indexOfName3250(
            labs3250: List<LaboratoryProfile3250>,
            name3250: String?
        ): Int {
            if (labs3250.isEmpty()) return -1
            val index3250 = labs3250.indexOfFirst { it.name3250 == name3250 }
            return if (index3250 >= 0) index3250 else 0
        }
    }
}
