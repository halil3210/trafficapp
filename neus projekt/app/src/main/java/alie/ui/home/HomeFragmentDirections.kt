package alie.ui.home

import android.os.Bundle
import androidx.navigation.NavDirections
import alie.R

object HomeFragmentDirections {

    fun actionHomeToAppDetail(packageName: String): NavDirections {
        return object : NavDirections {
            override val actionId: Int = R.id.action_home_to_app_detail
            override val arguments = Bundle().apply {
                putString("packageName", packageName)
            }
        }
    }
}
