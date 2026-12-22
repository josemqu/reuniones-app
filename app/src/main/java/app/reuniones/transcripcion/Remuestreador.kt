package app.reuniones.transcripcion

/**
 * Pasa audio PCM de 16 bits a 16 kHz mono promediando las muestras que caen en cada muestra de salida.
 * Solo usa enteros, así que es mucho más rápido que promediar con Double por muestra.
 * Guarda lo que le falta entre una llamada y la otra: no importa cómo se corte la entrada.
 */
class Remuestreador(private val hzEntrada: Int, private val canales: Int) {
    private var leidas = 0L
    private var emitidas = 0L
    private var suma = 0L
    private var cuenta = 0
    private var ultima: Short = 0

    /**
     * Procesa las primeras [cuantas] muestras de [entrada] (intercaladas por canal) y escribe el resultado en [salida].
     * Devuelve cuántas muestras escribió. [salida] tiene que tener lugar para `cuantas / canales * 16000 / hzEntrada + 2`.
     */
    fun procesar(entrada: ShortArray, cuantas: Int, salida: ShortArray): Int {
        var escritas = 0
        var i = 0
        while (i + canales <= cuantas) {
            var mono = 0
            for (c in 0 until canales) mono += entrada[i + c]
            i += canales
            suma += mono
            cuenta++
            leidas++
            while ((emitidas + 1) * hzEntrada <= leidas * HZ_SALIDA) {
                if (cuenta > 0) {
                    ultima = Math.floorDiv(suma, (cuenta * canales).toLong()).toShort()
                    suma = 0
                    cuenta = 0
                }
                salida[escritas++] = ultima
                emitidas++
            }
        }
        return escritas
    }

    companion object {
        const val HZ_SALIDA = 16000
    }
}
