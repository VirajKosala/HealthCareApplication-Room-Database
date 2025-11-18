package com.example.healthcare.ui.notifications

import android.content.Context
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible
import com.example.healthcare.R
import com.example.healthcare.ui.base.BaseFragment
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.Lifecycle
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import com.example.healthcare.data.repository.HealthRepository

@AndroidEntryPoint
class NotificationsFragment : BaseFragment() {

    override val layoutRes: Int = R.layout.fragment_notifications
    override val titleRes: Int = R.string.notifications

    @Inject lateinit var healthRepository: HealthRepository

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val recycler: RecyclerView = view.findViewById(R.id.notificationsRecycler)
        val empty: TextView = view.findViewById(R.id.notificationsEmpty)
        view.findViewById<View>(R.id.notificationsBackButton)?.setOnClickListener {
            findNavController().navigateUp()
        }

        recycler.layoutManager = LinearLayoutManager(requireContext())
        val adapter = NotificationsAdapter(emptyList(), { item ->
            // Mark as read in Room
            viewLifecycleOwner.lifecycleScope.launch {
                healthRepository.markNotificationRead(item.id)
            }
            recycler.post { (recycler.adapter as? NotificationsAdapter)?.updateItemRead(item.id, true) }
        }, { item ->
            com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                .setTitle("Delete notification?")
                .setMessage("Are you sure you want to delete this notification?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete") { _, _ ->
                    viewLifecycleOwner.lifecycleScope.launch {
                        healthRepository.deleteNotification(item.id)
                    }
                }
                .show()
        })
        recycler.adapter = adapter

        // Observe notifications from Room
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                healthRepository.observeNotifications().collect { list ->
                    val items = list.map { e ->
                        NotificationItem(
                            id = e.id,
                            title = e.title,
                            message = e.message,
                            meta = e.meta,
                            isRead = e.isRead
                        )
                    }
                    empty.isVisible = items.isEmpty()
                    adapter.submit(items)
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // When user navigates to any other bottom-tab or screen, remove Notifications
        // so returning to the app shows the current tab content (e.g., Home), not this screen.
        if (isAdded && !requireActivity().isChangingConfigurations) {
            runCatching { findNavController().popBackStack() }
        }
    }
}

