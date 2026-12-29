package app.hypou.explore

/** Presentation feedback uses exactly the shared price parser and inclusive range rules. */
internal data class ExploreFilterValidation(val minimumError:String?=null,val maximumError:String?=null){
    val valid:Boolean get()=minimumError==null&&maximumError==null
    companion object {
        fun from(minimum:String,maximum:String):ExploreFilterValidation{
            val lo=if(minimum.isBlank())0L else ExploreRules.parseCents(minimum)
            val hi=if(maximum.isBlank())-1L else ExploreRules.parseCents(maximum)
            val minError=if(lo==null)"Informe um valor mínimo válido." else null
            val maxError=when{
                hi==null -> "Informe um valor máximo válido."
                lo!=null&&hi>=0&&lo>hi -> "O máximo não pode ser menor que o mínimo."
                else -> null
            }
            return ExploreFilterValidation(minError,maxError)
        }
    }
}
