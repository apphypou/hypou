package app.hypou.account

import kotlinx.serialization.json.*

/** Profile/category receipts use only arrays of scalar row objects. Reject
 * duplicate decoded keys before JsonObject conversion can collapse evidence.
 * No general JSON/parser behavior changes outside the Android onboarding lane. */
internal class StrictAndroidOnboardingRows(private val raw:String) {
    private var at=0
    fun decode():List<JsonObject>{
        require(raw.length<=65_536)
        require(take('['))
        if(!take(']')){
            do{row()}while(take(','))
            require(take(']'))
        }
        space();require(at==raw.length)
        return Json.parseToJsonElement(raw).jsonArray.map{it.jsonObject}
    }
    private fun space(){while(at<raw.length && raw[at] in " \t\r\n")at++}
    private fun take(c:Char):Boolean{
        space()
        if(at>=raw.length || raw[at]!=c)return false
        at++;return true
    }
    private fun row(){
        require(take('{'))
        val keys=mutableSetOf<String>()
        if(!take('}')){
            do{
                space()
                val start=at;stringToken()
                val key=Json.parseToJsonElement(raw.substring(start,at)).jsonPrimitive.content
                require(keys.add(key) && take(':'))
                scalar()
            }while(take(','))
            require(take('}'))
        }
    }
    private fun scalar(){
        space();require(at<raw.length)
        when(raw[at]){
            '"'->stringToken()
            't'->literal("true")
            'f'->literal("false")
            'n'->literal("null")
            else->error("Unexpected onboarding row value.")
        }
    }
    private fun literal(expected:String){require(raw.startsWith(expected,at));at+=expected.length}
    private fun stringToken(){
        require(at<raw.length && raw[at++]=='"')
        while(at<raw.length){
            val c=raw[at++]
            if(c=='"')return
            require(c>='\u0020')
            if(c=='\\'){
                require(at<raw.length)
                val escaped=raw[at++]
                if(escaped=='u'){
                    repeat(4){require(at<raw.length && raw[at] in "0123456789abcdefABCDEF");at++}
                }else require(escaped in "\"\\/bfnrt")
            }
        }
        error("Unterminated onboarding row string.")
    }
}
