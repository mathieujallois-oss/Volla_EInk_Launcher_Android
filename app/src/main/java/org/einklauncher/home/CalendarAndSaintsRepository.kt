package org.einklauncher.home

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class UpcomingCalendarEvent(
    val eventId: Long,
    val title: String,
    val startMs: Long,
    val allDay: Boolean
)

object CalendarRepository {

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
            PackageManager.PERMISSION_GRANTED

    fun loadUpcomingEvents(context: Context, limit: Int = 12): List<UpcomingCalendarEvent> {
        if (!hasPermission(context)) return emptyList()
        val now = System.currentTimeMillis()
        val endWindow = now + 1000L * 60L * 60L * 24L * 14L

        val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(builder, now)
        ContentUris.appendId(builder, endWindow)

        val projection = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY
        )

        val list = mutableListOf<UpcomingCalendarEvent>()
        val seen = HashSet<String>()
        try {
            context.contentResolver.query(
                builder.build(),
                projection,
                null,
                null,
                "${CalendarContract.Instances.BEGIN} ASC"
            )?.use { cursor ->
                val idxId = cursor.getColumnIndex(CalendarContract.Instances.EVENT_ID)
                val idxTitle = cursor.getColumnIndex(CalendarContract.Instances.TITLE)
                val idxBegin = cursor.getColumnIndex(CalendarContract.Instances.BEGIN)
                val idxEnd = cursor.getColumnIndex(CalendarContract.Instances.END)
                val idxAllDay = cursor.getColumnIndex(CalendarContract.Instances.ALL_DAY)

                while (cursor.moveToNext()) {
                    val title = if (idxTitle >= 0) cursor.getString(idxTitle)?.trim() ?: "" else ""
                    if (title.isEmpty()) continue
                    val begin = if (idxBegin >= 0) cursor.getLong(idxBegin) else 0L
                    val end = if (idxEnd >= 0) cursor.getLong(idxEnd) else begin
                    val allDay = if (idxAllDay >= 0) cursor.getInt(idxAllDay) == 1 else false
                    if (end < now && !allDay) continue
                    val dedupKey = "$title|$begin|$allDay"
                    if (!seen.add(dedupKey)) continue
                    val eventId = if (idxId >= 0) cursor.getLong(idxId) else 0L
                    list.add(UpcomingCalendarEvent(eventId, title, begin, allDay))
                    if (list.size >= limit) break
                }
            }
        } catch (_: Exception) {}
        return list
    }

    fun loadNextEvent(context: Context): UpcomingCalendarEvent? {
        if (!hasPermission(context)) return null
        val now = System.currentTimeMillis()
        val endWindow = now + 1000L * 60L * 60L * 24L * 14L

        val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(builder, now)
        ContentUris.appendId(builder, endWindow)

        val projection = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY
        )

        var best: UpcomingCalendarEvent? = null
        try {
            context.contentResolver.query(
                builder.build(),
                projection,
                null,
                null,
                "${CalendarContract.Instances.BEGIN} ASC"
            )?.use { cursor ->
                val idxId = cursor.getColumnIndex(CalendarContract.Instances.EVENT_ID)
                val idxTitle = cursor.getColumnIndex(CalendarContract.Instances.TITLE)
                val idxBegin = cursor.getColumnIndex(CalendarContract.Instances.BEGIN)
                val idxEnd = cursor.getColumnIndex(CalendarContract.Instances.END)
                val idxAllDay = cursor.getColumnIndex(CalendarContract.Instances.ALL_DAY)

                while (cursor.moveToNext()) {
                    val title = if (idxTitle >= 0) cursor.getString(idxTitle)?.trim() ?: "" else ""
                    if (title.isEmpty()) continue
                    val begin = if (idxBegin >= 0) cursor.getLong(idxBegin) else 0L
                    val end = if (idxEnd >= 0) cursor.getLong(idxEnd) else begin
                    val allDay = if (idxAllDay >= 0) cursor.getInt(idxAllDay) == 1 else false
                    if (end < now && !allDay) continue
                    val eventId = if (idxId >= 0) cursor.getLong(idxId) else 0L
                    best = UpcomingCalendarEvent(eventId, title, begin, allDay)
                    break
                }
            }
        } catch (_: Exception) {}
        return best
    }

    fun formatUpcomingEvent(ev: UpcomingCalendarEvent): String {
        val nowCal = Calendar.getInstance(Locale.FRANCE)
        val evCal = Calendar.getInstance(Locale.FRANCE).apply { timeInMillis = ev.startMs }
        val sameYear = nowCal.get(Calendar.YEAR) == evCal.get(Calendar.YEAR)
        val dayDiff = evCal.get(Calendar.DAY_OF_YEAR) - nowCal.get(Calendar.DAY_OF_YEAR)

        val timeFmt = SimpleDateFormat("HH:mm", Locale.FRANCE)
        val dayFmt = SimpleDateFormat("EEE d/MM", Locale.FRANCE)

        val whenStr = when {
            sameYear && dayDiff == 0 -> if (ev.allDay) "Aujourd'hui" else "Auj. ${timeFmt.format(Date(ev.startMs))}"
            sameYear && dayDiff == 1 -> if (ev.allDay) "Demain" else "Dem. ${timeFmt.format(Date(ev.startMs))}"
            else -> {
                val d = dayFmt.format(Date(ev.startMs)).replaceFirstChar { it.uppercase(Locale.FRANCE) }
                if (ev.allDay) d else "$d · ${timeFmt.format(Date(ev.startMs))}"
            }
        }
        return "$whenStr — ${ev.title}"
    }
}

object FrenchSaintsCalendar {

    private val SAINTS_BY_MONTH: Array<Array<String>> = arrayOf(
        arrayOf(
            "Jour de l'An", "St Basile", "Ste Geneviève", "St Odilon", "St Édouard",
            "Épiphanie", "St Raymond", "St Lucien", "Ste Alix", "St Guillaume",
            "St Paulin", "Ste Tatiana", "Ste Yvette", "Ste Nina", "St Rémi",
            "St Marcel", "Ste Roseline", "Ste Prisca", "St Marius", "St Sébastien",
            "Ste Agnès", "St Vincent", "St Barnard", "St François de Sales", "Conv. de St Paul",
            "Ste Paule", "Ste Angèle", "St Thomas d'Aquin", "St Gildas", "Ste Martine", "Ste Marcelle"
        ),
        arrayOf(
            "Ste Ella", "Présentation", "St Blaise", "Ste Véronique", "Ste Agathe",
            "St Gaston", "Ste Eugénie", "Ste Jacqueline", "Ste Apolline", "St Arnaud",
            "N.-D. de Lourdes", "St Félix", "Ste Béatrice", "St Valentin", "St Claude",
            "Ste Julienne", "St Alexis", "Ste Bernadette", "St Gabin", "Ste Aimée",
            "St Damien", "Ste Isabelle", "St Lazare", "St Modeste", "St Roméo",
            "St Nestor", "Ste Honorine", "St Romain", "St Auguste"
        ),
        arrayOf(
            "St Aubin", "St Charles le Bon", "St Guénolé", "St Casimir", "Ste Olive",
            "Ste Colette", "Ste Félicité", "St Jean de Dieu", "Ste Françoise", "St Vivien",
            "Ste Rosine", "Ste Justine", "St Rodrigue", "Ste Mathilde", "Ste Louise",
            "Ste Bénédicte", "St Patrick", "St Cyrille", "St Joseph", "St Herbert",
            "Ste Clémence", "Ste Léa", "St Victorien", "Ste Catherine de Suède", "Annonciation",
            "Ste Larissa", "St Habib", "St Gontran", "Ste Gwladys", "St Amédée", "St Benjamin"
        ),
        arrayOf(
            "St Hugues", "Ste Sandrine", "St Richard", "St Isidore", "Ste Irène",
            "St Marcellin", "St Jean-Baptiste de la Salle", "Ste Julie", "St Gautier", "St Fulbert",
            "St Stanislas", "St Jules", "Ste Ida", "St Maxime", "St Paterne",
            "St Benoît-Joseph", "St Anicet", "St Parfait", "Ste Emma", "Ste Odette",
            "St Anselme", "St Alexandre", "St Georges", "St Fidèle", "St Marc",
            "Ste Alida", "Ste Zita", "Ste Valérie", "Ste Catherine de Sienne", "St Robert"
        ),
        arrayOf(
            "St Joseph Artisan", "St Boris", "Sts Philippe & Jacques", "St Sylvain", "Ste Judith",
            "Ste Prudence", "Ste Gisèle", "St Désiré", "Ste Pacôme", "Ste Solange",
            "Ste Estelle", "St Achille", "Ste Rolande", "St Matthias", "Ste Denise",
            "St Honoré", "St Pascal", "St Éric", "St Yves", "St Bernardin",
            "St Constantin", "St Émile", "St Didier", "St Donatien", "Ste Sophie",
            "St Bérenger", "St Augustin", "St Germain", "St Aymar", "St Ferdinand", "Visitation"
        ),
        arrayOf(
            "St Justin", "Ste Blandine", "St Kévin", "Ste Clotilde", "St Igor",
            "St Norbert", "St Gilbert", "St Médard", "Ste Diane", "St Landry",
            "St Barnabé", "St Guy", "St Antoine de Padoue", "St Élisée", "Ste Germaine",
            "St Jean-François Régis", "St Hervé", "St Léonce", "St Romuald", "St Silvère",
            "St Rodolphe", "St Alban", "Ste Audrey", "St Jean-Baptiste", "St Prosper",
            "St Anthelme", "St Fernand", "Ste Irénée", "Sts Pierre & Paul", "St Martial"
        ),
        arrayOf(
            "St Thierry", "St Martinien", "St Thomas", "St Florent", "St Antoine",
            "Ste Mariette", "St Raoul", "St Thibault", "Ste Amandine", "St Ulrich",
            "St Benoît", "St Olivier", "Sts Henri & Joël", "St Camille", "St Donald",
            "N.-D. du Mont-Carmel", "Ste Charlotte", "St Frédéric", "St Arsène", "Ste Marina",
            "St Victor", "Ste Marie-Madeleine", "Ste Brigitte", "Ste Christine", "St Jacques",
            "Sts Anne & Joachim", "Ste Nathalie", "St Samson", "Ste Marthe", "Ste Juliette", "St Ignace de Loyola"
        ),
        arrayOf(
            "St Alphonse", "St Julien Eymard", "Ste Lydie", "St Jean-Marie Vianney", "St Abel",
            "Transfiguration", "St Gaétan", "St Dominique", "St Amour", "St Laurent",
            "Ste Claire", "Ste Clarisse", "St Hippolyte", "St Évrard", "Assomption",
            "St Armel", "St Hyacinthe", "Ste Hélène", "St Jean Eudes", "St Bernard",
            "St Christophe", "St Fabrice", "Ste Rose de Lima", "St Barthélemy", "St Louis",
            "Ste Natacha", "Ste Monique", "St Augustin", "Ste Sabine", "St Fiacre", "St Aristide"
        ),
        arrayOf(
            "St Gilles", "Ste Ingrid", "St Grégoire", "Ste Rosalie", "Ste Raïssa",
            "St Bertrand", "Ste Reine", "Nativité de Marie", "St Alain", "Ste Inès",
            "St Adelphe", "St Apollinaire", "St Aimé", "La Croix Glorieuse", "St Roland",
            "Ste Édith", "St Renaud", "Ste Nadège", "Ste Émilie", "St Davy",
            "St Matthieu", "St Maurice", "St Constant", "Ste Thècle", "St Hermann",
            "Sts Côme & Damien", "St Vincent de Paul", "St Venceslas", "St Michel", "St Jérôme"
        ),
        arrayOf(
            "Ste Thérèse de l'Enfant-Jésus", "St Léger", "St Gérard", "St François d'Assise", "Ste Fleur",
            "St Bruno", "St Serge", "Ste Pélagie", "St Denis", "St Ghislain",
            "St Firmin", "St Wilfried", "St Géraud", "St Juste", "Ste Thérèse d'Avila",
            "Ste Edwige", "St Baudouin", "St Luc", "St René", "Ste Adeline",
            "Ste Céline", "Ste Élodie", "St Jean de Capistran", "St Florentin", "St Crépin",
            "St Dimitri", "Ste Émeline", "Sts Simon & Jude", "St Narcisse", "Ste Bienvenue", "St Quentin"
        ),
        arrayOf(
            "Toussaint", "Défunts", "St Hubert", "St Charles", "Ste Sylvie",
            "Ste Bertille", "Ste Carine", "St Geoffroy", "St Théodore", "St Léon",
            "St Martin", "St Christian", "St Brice", "St Sidoine", "St Albert",
            "Ste Marguerite", "Ste Élisabeth", "Ste Aude", "St Tanguy", "St Edmond",
            "Présentation de Marie", "Ste Cécile", "St Clément", "Ste Flora", "Ste Catherine",
            "Ste Delphine", "St Séverin", "St Jacques de la Marche", "St Saturnin", "St André"
        ),
        arrayOf(
            "Ste Florence", "Ste Viviane", "St François-Xavier", "Ste Barbara", "St Gérald",
            "St Nicolas", "St Ambroise", "Immaculée Conception", "St Pierre Fourier", "St Romaric",
            "St Daniel", "Ste Jeanne-Françoise", "Ste Lucie", "Ste Odile", "Ste Ninon",
            "Ste Alice", "St Gaël", "St Gatien", "St Urbain", "St Théophile",
            "St Pierre Canisius", "Ste Françoise-Xavière", "St Armand", "Ste Adèle", "Noël",
            "St Étienne", "St Jean", "Sts Innocents", "St David", "St Roger", "St Sylvestre"
        )
    )

    fun getTodaySaint(): String {
        val cal = Calendar.getInstance(Locale.FRANCE)
        val monthIdx = cal.get(Calendar.MONTH).coerceIn(0, 11)
        val dayIdx = (cal.get(Calendar.DAY_OF_MONTH) - 1).coerceIn(0, SAINTS_BY_MONTH[monthIdx].lastIndex)
        return SAINTS_BY_MONTH[monthIdx][dayIdx]
    }
}
