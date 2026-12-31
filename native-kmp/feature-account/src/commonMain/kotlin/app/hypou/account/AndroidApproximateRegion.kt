package app.hypou.account

import kotlinx.serialization.json.*
import kotlin.math.floor

/** Only an approximate selected region survives parsing. Raw provider point,
 * address, ID, and other source data are never retained or accepted by writes. */
@ConsistentCopyVisibility
internal data class AndroidApproximateRegion private constructor(
    val label:String,val latitudeTenths:Int,val longitudeTenths:Int
) {
    val latitude:Double get()=latitudeTenths/10.0
    val longitude:Double get()=longitudeTenths/10.0
    companion object {
        fun fromFeature(label:String,latitude:Double,longitude:Double):AndroidApproximateRegion? {
            if(label.isBlank() || label.length>100 || label.any{it.isISOControl()} ||
                !latitude.isFinite() || latitude !in -90.0..90.0 ||
                !longitude.isFinite() || longitude !in -180.0..180.0)return null
            // Match production approximateLocation.ts / JS Math.round:
            // ties toward +infinity, including negative coordinates.
            val lat=floor(latitude*10.0+0.5).toInt()
            val lng=floor(longitude*10.0+0.5).toInt()
            return AndroidApproximateRegion(label,lat,lng)
        }
    }
}

/** Production parity: country BR, named city/region/neighborhood instead of
 * POIs, at most ten suggestions. Fail closed on malformed shape, excessive
 * bytes/depth or an unrepresentable point. No provider request exists here. */
internal object AndroidRegionSuggestions {
    private val places=setOf("city","town","village","municipality","suburb","neighbourhood",
        "quarter","state","county","region","locality")
    private val allowedKeys=setOf("place","boundary")
    private fun JsonObject.text(key:String):String?=(get(key) as? JsonPrimitive)?.takeIf{it.isString}?.content
    private fun JsonElement.number():Double?=(this as? JsonPrimitive)?.takeUnless{it.isString}?.doubleOrNull
    fun decode(raw:String):List<AndroidApproximateRegion>{
        val root=uniqueBoundedRegionJson(raw) as? JsonObject ?:return emptyList()
        val features=root["features"] as? JsonArray ?:return emptyList()
        if(features.size>15)return emptyList()
        val result=mutableListOf<AndroidApproximateRegion>();val seen=mutableSetOf<Triple<String,Int,Int>>()
        for(feature in features){
            val f=feature as? JsonObject ?:continue
            val properties=f["properties"] as? JsonObject ?:continue
            if(properties.text("countrycode")!="BR")continue
            val osmKey=properties.text("osm_key")
            if(osmKey!=null && osmKey !in allowedKeys)continue
            if(properties.text("osm_value") !in places && properties.text("type") !in places)continue
            val names=listOfNotNull(properties.text("name"),properties.text("city"),properties.text("state"))
                .filter(String::isNotBlank)
            val label=names.filterIndexed{index,value->index==0 || value!=names[index-1]}.joinToString(", ")
            val geometry=f["geometry"] as? JsonObject ?:continue
            if(geometry.text("type")!="Point")continue
            val coords=geometry["coordinates"] as? JsonArray ?:continue
            if(coords.size!=2)continue
            val lng=coords[0].number() ?:continue;val lat=coords[1].number() ?:continue
            val region=AndroidApproximateRegion.fromFeature(label,lat,lng) ?:continue
            if(seen.add(Triple(region.label.lowercase(),region.latitudeTenths,region.longitudeTenths)))result+=region
            if(result.size==10)break
        }
        return result
    }
}

/** Bound lexical JSON shape and decoded object keys before the JSON library
 * can collapse duplicates. Numeric coordinates are admitted only after
 * separate exact type/range/receipt checks. */
internal fun uniqueBoundedRegionJson(raw:String):JsonElement? {
    if(raw.length>32768 || raw.encodeToByteArray().size>32768)return null
    val frames=mutableListOf<MutableSet<String>?>()
    var at=0
    while(at<raw.length){
        when(raw[at]){
            '{'->{frames.add(mutableSetOf());if(frames.size>8)return null;at++}
            '['->{frames.add(null);if(frames.size>8)return null;at++}
            '}'->{
                if(frames.isEmpty() || frames.last()==null)return null
                frames.removeAt(frames.lastIndex);at++
            }
            ']'->{
                if(frames.isEmpty() || frames.last()!=null)return null
                frames.removeAt(frames.lastIndex);at++
            }
            '"'->{
                val start=at++;var closed=false
                while(at<raw.length){
                    val c=raw[at++]
                    if(c=='"'){closed=true;break}
                    if(c=='\\'){if(at>=raw.length)return null;at++}
                    else if(c<'\u0020')return null
                }
                if(!closed)return null
                var look=at
                while(look<raw.length && raw[look] in " \t\r\n")look++
                if(look<raw.length && raw[look]==':'){
                    val keys=frames.lastOrNull() ?:return null
                    val key=runCatching{Json.parseToJsonElement(raw.substring(start,at)).jsonPrimitive.content}.getOrNull()
                        ?:return null
                    if(!keys.add(key))return null
                }
            }
            else->at++
        }
    }
    if(frames.isNotEmpty())return null
    return runCatching{Json.parseToJsonElement(raw)}.getOrNull()
}

/** The UI submits only after an explicit suggestion tap. No arbitrary numeric
 * coordinate entry, no GPS, no automatic search or location permission. */
internal class AndroidRegionQueryFence {
    private var generation:Any=Any()
    private var retired=false
    fun advance():Any {generation=Any();return generation}
    fun current(ticket:Any?)=ticket!=null && !retired && generation===ticket
    fun retire(){retired=true;generation=Any()}
}
