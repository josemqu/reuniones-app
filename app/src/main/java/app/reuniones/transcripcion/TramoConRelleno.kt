package app.reuniones.transcripcion

import kotlin.math.min

/** Un tramo del audio a 16 kHz que se manda al modelo: [desde] y [muestras] ya incluyen el relleno de silencio anterior. */
data class TramoConRelleno(val desde: Long, val muestras: Int) {
    companion object {
        /** 0,2 s a 16 kHz. */
        const val RELLENO_MAXIMO = 3_200L

        /** Con un hueco más chico que esto no se rellena: es ruido de redondeo del VAD. */
        private const val HUECO_MINIMO = 800L

        /**
         * El VAD a veces empieza un poco tarde y se pierde la primera palabra.
         * Si antes del tramo ([inicio], [largo] en muestras) hay un hueco desde [finAnterior], se suma hasta 0,2 s de ese hueco.
         */
        fun de(inicio: Long, largo: Int, finAnterior: Long): TramoConRelleno {
            val hueco = inicio - finAnterior
            val relleno = if (hueco > HUECO_MINIMO) min(RELLENO_MAXIMO, hueco) else 0L
            return TramoConRelleno(inicio - relleno, largo + relleno.toInt())
        }
    }
}
