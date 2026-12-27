package com.dg.precaldnp.monetization

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import java.security.MessageDigest

object FirebaseUsage3250 {
    data class UsageUpdate3250(
        val count3250: Int,
        val recorded3250: Boolean
    )

    fun readCount3250(
        type3250: PrecalTrialUsage3250.Type3250,
        initialCount3250: Int,
        callback3250: (Result<Int>) -> Unit
    ) {
        val uid3250 = FirebaseAuth.getInstance().currentUser?.uid
        if (uid3250 == null) {
            callback3250(Result.failure(IllegalStateException("Firebase account is required")))
            return
        }

        val reference3250 = FirebaseFirestore.getInstance()
            .collection("users")
            .document(uid3250)
            .collection("usage")
            .document(type3250.name)
        val seed3250 = initialCount3250.coerceIn(0, PrecalTrialUsage3250.FREE_LIMIT_3250)

        FirebaseFirestore.getInstance().runTransaction { transaction3250 ->
            val snapshot3250 = transaction3250.get(reference3250)
            if (snapshot3250.exists()) {
                snapshot3250.getLong("count")?.toInt()
                    ?: throw IllegalStateException("Invalid usage counter")
            } else {
                transaction3250.set(
                    reference3250,
                    mapOf(
                        "count" to seed3250,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                seed3250
            }
        }.addOnSuccessListener { count3250 ->
            callback3250(Result.success(count3250))
        }.addOnFailureListener { error3250 ->
            callback3250(Result.failure(error3250))
        }
    }

    fun recordUsage3250(
        type3250: PrecalTrialUsage3250.Type3250,
        evidence3250: String?,
        callback3250: (Result<UsageUpdate3250>) -> Unit
    ) {
        val uid3250 = FirebaseAuth.getInstance().currentUser?.uid
        if (uid3250 == null) {
            callback3250(Result.failure(IllegalStateException("Firebase account is required")))
            return
        }
        if (evidence3250.isNullOrBlank()) {
            callback3250(Result.failure(IllegalArgumentException("Measurement evidence is missing")))
            return
        }

        val eventId3250 = MessageDigest.getInstance("SHA-256")
            .digest((type3250.name + "|" + evidence3250).toByteArray(Charsets.UTF_8))
            .joinToString("") { byte3250 -> "%02x".format(byte3250.toInt() and 0xff) }
        val user3250 = FirebaseFirestore.getInstance()
            .collection("users")
            .document(uid3250)
        val usageReference3250 = user3250.collection("usage").document(type3250.name)
        val eventReference3250 = user3250.collection("measurementEvents").document(eventId3250)

        FirebaseFirestore.getInstance().runTransaction { transaction3250 ->
            val event3250 = transaction3250.get(eventReference3250)
            val usage3250 = transaction3250.get(usageReference3250)
            val count3250 = usage3250.getLong("count")?.toInt() ?: 0

            if (event3250.exists() || count3250 >= PrecalTrialUsage3250.FREE_LIMIT_3250) {
                return@runTransaction UsageUpdate3250(
                    count3250,
                    recorded3250 = event3250.exists()
                )
            }

            transaction3250.set(
                usageReference3250,
                mapOf(
                    "count" to count3250 + 1,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            transaction3250.set(
                eventReference3250,
                mapOf(
                    "type" to type3250.name,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            UsageUpdate3250(count3250 + 1, recorded3250 = true)
        }.addOnSuccessListener { update3250 ->
            callback3250(Result.success(update3250))
        }.addOnFailureListener { error3250 ->
            callback3250(Result.failure(error3250))
        }
    }
}
