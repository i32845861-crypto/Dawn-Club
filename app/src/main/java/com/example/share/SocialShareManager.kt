package com.example.share

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.Log
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

data class MorningVictorySummary(
    val displayName: String,
    val wakeTimeText: String,
    val currentStreak: Int,
    val onTimeRate: Int,
    val sleepDurationText: String,
    val challengeTitle: String? = null,
    val globalRank: Int? = null
)

object SocialShareManager {
    private const val TAG = "SocialShareManager"

    /**
     * Renders a high-resolution 1080x1350 Morning Victory Card PNG using Android Canvas,
     * writes it to FileProvider cache, and opens Android's social share chooser with image + caption.
     */
    fun shareMorningVictoryCard(context: Context, summary: MorningVictorySummary): Boolean {
        return try {
            val bitmap = renderVictoryCardBitmap(summary)
            val cacheDir = File(context.cacheDir, "shared_cards").apply { mkdirs() }
            val imageFile = File(cacheDir, "dawnclub_win_${System.currentTimeMillis()}.png")
            FileOutputStream(imageFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            bitmap.recycle()

            val authority = "${context.packageName}.fileprovider"
            val contentUri = FileProvider.getUriForFile(context, authority, imageFile)

            val caption = buildString {
                append("Up on time at ${summary.wakeTimeText} with DawnClub! ")
                append("${summary.currentStreak}-day streak • ${summary.onTimeRate}% on-time rate")
                if (summary.sleepDurationText.isNotBlank()) {
                    append(" • ${summary.sleepDurationText} rested")
                }
                summary.challengeTitle?.let { append(" • $it") }
                append(" #DawnClub #MorningChallenge")
            }

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, contentUri)
                putExtra(Intent.EXTRA_TEXT, caption)
                putExtra(Intent.EXTRA_SUBJECT, "My DawnClub Morning Streak")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            val chooser = Intent.createChooser(shareIntent, "Share your morning win")
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to share morning victory card", e)
            false
        }
    }

    /**
     * Shares a Wake-Up Duel or Morning Challenge Room invite with room code and target wake time.
     */
    fun shareRoomInvite(
        context: Context,
        roomTitle: String,
        roomType: String,
        targetTimeText: String,
        inviteCode: String
    ) {
        val kind = if (roomType == "DUEL") "1v1 Wake-Up Duel" else "Morning Challenge Room"
        val message = "I challenge you to a $kind on DawnClub!\n" +
            "Room: $roomTitle\n" +
            "Target Wake-Up: $targetTimeText\n" +
            "Invite Code: $inviteCode\n" +
            "Open DawnClub → Challenges → Join Code and enter $inviteCode!"

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Join my DawnClub $kind!")
            putExtra(Intent.EXTRA_TEXT, message)
        }
        val chooser = Intent.createChooser(intent, "Invite to $kind")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    /**
     * Shares a Host-Device LAN server address (IP:Port) and invite code so up to 50 friends
     * on the same network can connect directly to the host device server.
     */
    fun shareHostServerInvite(
        context: Context,
        roomTitle: String,
        hostAddress: String,
        port: Int,
        targetTimeText: String,
        inviteCode: String,
        maxCapacity: Int
    ) {
        val message = "Join my DawnClub Host-Device Server Room (up to $maxCapacity competitors)!\n" +
            "Room: $roomTitle\n" +
            "Target Wake-Up: $targetTimeText\n" +
            "Host Server: $hostAddress:$port\n" +
            "Invite Code: $inviteCode\n" +
            "Open DawnClub → Challenges → Host Server → Connect to Host IP!"

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Join my DawnClub Host Room ($hostAddress:$port)")
            putExtra(Intent.EXTRA_TEXT, message)
        }
        val chooser = Intent.createChooser(intent, "Share Host Server Invite")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    private fun renderVictoryCardBitmap(summary: MorningVictorySummary): Bitmap {
        val width = 1080
        val height = 1350
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // 1. Deep Twilight-to-Dawn sky gradient
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, height.toFloat(),
                intArrayOf(
                    Color.parseColor("#0B0F1B"),
                    Color.parseColor("#181E35"),
                    Color.parseColor("#2E1F33"),
                    Color.parseColor("#4D2B24")
                ),
                floatArrayOf(0f, 0.48f, 0.78f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // 2. Radiant rising sun glow behind horizon
        val sunGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                width * 0.5f, height * 0.34f, 440f,
                intArrayOf(
                    Color.parseColor("#99FFB03A"),
                    Color.parseColor("#44FF6B4A"),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(width * 0.5f, height * 0.34f, 440f, sunGlowPaint)

        val sunDiscPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                width * 0.5f, height * 0.22f, width * 0.5f, height * 0.42f,
                Color.parseColor("#FFD26A"),
                Color.parseColor("#FF6B4A"),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(width * 0.5f, height * 0.33f, 130f, sunDiscPaint)

        // 3. Header pill
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#33FFB03A")
        }
        val pillRect = RectF(width * 0.5f - 210f, 90f, width * 0.5f + 210f, 158f)
        canvas.drawRoundRect(pillRect, 34f, 34f, pillPaint)

        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FFB03A")
            textSize = 36f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.12f
        }
        canvas.drawText("DAWNCLUB", width * 0.5f, 137f, brandPaint)

        // 4. Giant wake-up time
        val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F8FAFF")
            textSize = 152f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(summary.wakeTimeText, width * 0.5f, 650f, timePaint)

        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2EE5B5")
            textSize = 42f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("ON-TIME WAKE-UP VERIFIED", width * 0.5f, 720f, subtitlePaint)

        // 5. Stat cards row
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CC151B2C")
        }
        val cardStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#44FFB03A")
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }

        val leftCard = RectF(90f, 800f, 520f, 1020f)
        val rightCard = RectF(560f, 800f, 990f, 1020f)
        canvas.drawRoundRect(leftCard, 36f, 36f, cardPaint)
        canvas.drawRoundRect(leftCard, 36f, 36f, cardStroke)
        canvas.drawRoundRect(rightCard, 36f, 36f, cardPaint)
        canvas.drawRoundRect(rightCard, 36f, 36f, cardStroke)

        val metricValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FFB03A")
            textSize = 84f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val metricLblPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B6C2DE")
            textSize = 30f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        canvas.drawText("${summary.currentStreak}d", leftCard.centerX(), 910f, metricValPaint)
        canvas.drawText("WAKE STREAK", leftCard.centerX(), 972f, metricLblPaint)

        metricValPaint.color = Color.parseColor("#2EE5B5")
        canvas.drawText("${summary.onTimeRate}%", rightCard.centerX(), 910f, metricValPaint)
        canvas.drawText("ON-TIME RATE", rightCard.centerX(), 972f, metricLblPaint)

        // 6. Footer details (Sleep duration + Challenge + Player name)
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E6ECF8")
            textSize = 36f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        val metaLine = buildString {
            append(summary.displayName)
            if (summary.sleepDurationText.isNotBlank()) append("  •  Rested ${summary.sleepDurationText}")
            summary.globalRank?.let { append("  •  Rank #$it") }
        }
        canvas.drawText(metaLine, width * 0.5f, 1135f, footerPaint)

        if (!summary.challengeTitle.isNullOrBlank()) {
            val challengePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#FFB03A")
                textSize = 34f
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            canvas.drawText("Challenge: ${summary.challengeTitle}", width * 0.5f, 1200f, challengePaint)
        }

        val taglinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#8D99B8")
            textSize = 28f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("Rise together. Own every morning.", width * 0.5f, 1280f, taglinePaint)

        return bitmap
    }
}
