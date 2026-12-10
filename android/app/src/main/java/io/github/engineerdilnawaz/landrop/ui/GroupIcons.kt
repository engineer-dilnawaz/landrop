package io.github.engineerdilnawaz.landrop.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import io.github.engineerdilnawaz.landrop.R

/** A group's drawn picture, as apps/web/app/group-icons.tsx: an id members share, a label, and words a name may suggest it by. */
class GroupIcon(val id: String, val label: String, val res: Int, words: String) {
    val words = words.split(" ").toSet()
}

/** The group icons, in group-icons.tsx's order; the PNGs come from apps/web/scripts/android-avatars.mts. */
val GROUP_ICONS = listOf(
    GroupIcon("people", "Group", R.drawable.group_people, "group team crew gang everyone"),
    GroupIcon("family", "Family", R.drawable.group_family, "family mum mom dad parents kids fam brothers sisters cousins"),
    GroupIcon("home", "Home", R.drawable.group_home, "home house flat flatmates roommates neighbours"),
    GroupIcon("work", "Work", R.drawable.group_work, "work office job colleagues business meeting project"),
    GroupIcon("chat", "Friends", R.drawable.group_chat, "friends chat besties buddies mates talk"),
    GroupIcon("games", "Games", R.drawable.group_games, "games gaming play xbox playstation fifa squad"),
    GroupIcon("music", "Music", R.drawable.group_music, "music band songs playlist concert choir"),
    GroupIcon("study", "Study", R.drawable.group_study, "study school class uni university college homework exam books"),
    GroupIcon("travel", "Trip", R.drawable.group_travel, "trip travel holiday flight vacation tour journey"),
    GroupIcon("sport", "Sport", R.drawable.group_sport, "sport football soccer match team cricket league"),
    GroupIcon("food", "Food", R.drawable.group_food, "food dinner lunch pizza eat recipes cooking brunch"),
    GroupIcon("coffee", "Coffee", R.drawable.group_coffee, "coffee cafe tea break chill hangout"),
    GroupIcon("party", "Party", R.drawable.group_party, "party birthday celebration bday wedding event"),
    GroupIcon("code", "Code", R.drawable.group_code, "code dev developers engineering tech it programming hackathon"),
    GroupIcon("camera", "Photos", R.drawable.group_camera, "photos pictures camera photography memories pics"),
    GroupIcon("movies", "Movies", R.drawable.group_movies, "movies movie film cinema series tv netflix watch"),
    GroupIcon("ideas", "Ideas", R.drawable.group_ideas, "ideas brainstorm plans thoughts"),
    GroupIcon("nature", "Outdoors", R.drawable.group_nature, "outdoors nature hiking garden park camping walk"),
    GroupIcon("star", "Favourites", R.drawable.group_star, "favourites favorites star best vip important"),
    GroupIcon("pets", "Pets", R.drawable.group_pets, "pets dog dogs cat cats puppy animals"),
    GroupIcon("shopping", "Shopping", R.drawable.group_shopping, "shopping shop groceries buy deals market"),
    GroupIcon("rocket", "Launch", R.drawable.group_rocket, "launch startup rocket goals side project"),
    GroupIcon("beach", "Holiday", R.drawable.group_beach, "holiday beach summer sea weekend sun"),
    GroupIcon("fitness", "Fitness", R.drawable.group_fitness, "fitness gym workout running training yoga health"),
)

/** A group's icon, or the default for none or one this version doesn't draw. */
fun groupIcon(id: String?) = GROUP_ICONS.firstOrNull { it.id == id } ?: GROUP_ICONS[0]

/** The icon a group's name suggests ("Family dinner" → family), or null. */
fun iconForName(name: String): GroupIcon? {
    val words = Regex("\\p{L}+").findAll(name.lowercase()).map { it.value }.toSet()
    return GROUP_ICONS.firstOrNull { icon -> words.any { it in icon.words } }
}

@Composable
fun GroupIconArt(id: String?, modifier: Modifier = Modifier) {
    val icon = groupIcon(id)
    Image(painterResource(icon.res), icon.label, modifier.clip(CircleShape))
}
