package com.example.data.network

import java.net.URLDecoder

object LocalServerJsonUtils {

    fun parseQueryParams(query: String): Map<String, String> {
        val result = mutableMapOf<String, String>()
        if (query.isEmpty()) return result
        query.split("&").forEach { param ->
            val parts = param.split("=", limit = 2)
            val key = URLDecoder.decode(parts[0], "UTF-8")
            val value = if (parts.size > 1) URLDecoder.decode(parts[1], "UTF-8") else ""
            result[key] = value
        }
        return result
    }

    fun toJsonString(obj: Any?): String {
        return when (obj) {
            is Map<*, *> -> {
                val json = org.json.JSONObject()
                obj.forEach { (key, value) ->
                    if (key != null) {
                        json.put(key.toString(), toJsonElement(value))
                    }
                }
                json.toString()
            }
            is List<*> -> {
                val array = org.json.JSONArray()
                obj.forEach { item ->
                    array.put(toJsonElement(item))
                }
                array.toString()
            }
            else -> org.json.JSONObject.wrap(obj)?.toString() ?: "null"
        }
    }

    fun toJsonElement(obj: Any?): Any {
        return when (obj) {
            is Map<*, *> -> {
                val json = org.json.JSONObject()
                obj.forEach { (key, value) ->
                    if (key != null) {
                        json.put(key.toString(), toJsonElement(value))
                    }
                }
                json
            }
            is List<*> -> {
                val array = org.json.JSONArray()
                obj.forEach { item ->
                    array.put(toJsonElement(item))
                }
                array
            }
            null -> org.json.JSONObject.NULL
            else -> obj
        }
    }

    fun parseJsonToMap(jsonStr: String): Map<String, Any?> {
        if (jsonStr.trim().isEmpty()) return emptyMap()
        return try {
            val json = org.json.JSONObject(jsonStr)
            jsonToMap(json)
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun jsonToMap(json: org.json.JSONObject): Map<String, Any?> {
        val map = mutableMapOf<String, Any?>()
        val keys = json.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val value = json.get(key)
            map[key] = when (value) {
                is org.json.JSONObject -> jsonToMap(value)
                is org.json.JSONArray -> jsonToList(value)
                org.json.JSONObject.NULL -> null
                else -> value
            }
        }
        return map
    }

    fun jsonToList(array: org.json.JSONArray): List<Any?> {
        val list = mutableListOf<Any?>()
        for (i in 0 until array.length()) {
            val value = array.get(i)
            list.add(
                when (value) {
                    is org.json.JSONObject -> jsonToMap(value)
                    is org.json.JSONArray -> jsonToList(value)
                    org.json.JSONObject.NULL -> null
                    else -> value
                }
            )
        }
        return list
    }
}
