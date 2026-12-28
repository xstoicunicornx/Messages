package org.fossify.messages.activities

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import org.fossify.commons.extensions.areSystemAnimationsEnabled
import org.fossify.commons.extensions.beGoneIf
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.extensions.hideKeyboard
import org.fossify.commons.extensions.viewBinding
import org.fossify.commons.helpers.NavigationIcon
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.messages.R
import org.fossify.messages.adapters.UnknownSendersAdapter
import org.fossify.messages.databinding.ActivityUnknownSendersBinding
import org.fossify.messages.extensions.config
import org.fossify.messages.extensions.conversationsDB
import org.fossify.messages.extensions.partitionUnknownConversations
import org.fossify.messages.helpers.SenderLookupCache
import org.fossify.messages.helpers.THREAD_ID
import org.fossify.messages.helpers.THREAD_TITLE
import org.fossify.messages.models.Conversation
import org.fossify.messages.models.Events
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode

class UnknownSendersActivity : SimpleActivity() {
    private var bus: EventBus? = null
    private val binding by viewBinding(ActivityUnknownSendersBinding::inflate)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(binding.root)
        setupOptionsMenu()

        setupEdgeToEdge(padBottomImeAndSystem = listOf(binding.conversationsList))
        setupMaterialScrollListener(
            scrollingView = binding.conversationsList,
            topAppBar = binding.unknownSendersAppbar
        )

        bus = EventBus.getDefault()
        try {
            bus!!.register(this)
        } catch (_: Exception) {
        }
    }

    override fun onResume() {
        super.onResume()
        // the screen only exists while unknown senders are silenced
        if (!config.silenceUnknownSenders) {
            finish()
            return
        }

        setupTopAppBar(binding.unknownSendersAppbar, NavigationIcon.Arrow)
        SenderLookupCache.recheck()
        loadUnknownSenderConversations()
    }

    override fun onDestroy() {
        super.onDestroy()
        bus?.unregister(this)
    }

    private fun setupOptionsMenu() {
        binding.unknownSendersToolbar.inflateMenu(R.menu.unknown_senders_menu)
        binding.unknownSendersToolbar.setOnMenuItemClickListener { menuItem ->
            when (menuItem.itemId) {
                // the main list picks up the changes when it resumes
                R.id.refresh_known_senders -> {
                    SenderLookupCache.clear()
                    loadUnknownSenderConversations()
                }

                else -> return@setOnMenuItemClickListener false
            }
            return@setOnMenuItemClickListener true
        }
    }

    private fun loadUnknownSenderConversations() {
        binding.conversationsProgressBar.show()
        ensureBackgroundThread {
            val conversations = try {
                partitionUnknownConversations(conversationsDB.getNonArchived()).second
            } catch (_: Exception) {
                ArrayList()
            }

            runOnUiThread {
                binding.conversationsProgressBar.hide()
                setupConversations(conversations)
            }
        }
    }

    @SuppressLint("NotifyDataSetChanged")
    private fun getOrCreateConversationsAdapter(): UnknownSendersAdapter {
        var currAdapter = binding.conversationsList.adapter
        if (currAdapter == null) {
            hideKeyboard()
            currAdapter = UnknownSendersAdapter(
                activity = this,
                recyclerView = binding.conversationsList,
                onRefresh = { binding.conversationsList.adapter?.notifyDataSetChanged() },
                itemClick = { handleConversationClick(it) }
            )

            binding.conversationsList.adapter = currAdapter
            if (areSystemAnimationsEnabled) {
                binding.conversationsList.scheduleLayoutAnimation()
            }
        }
        return currAdapter as UnknownSendersAdapter
    }

    private fun setupConversations(conversations: ArrayList<Conversation>) {
        val sortedConversations = conversations.sortedWith(
            compareByDescending<Conversation> { config.pinnedConversations.contains(it.threadId.toString()) }
                .thenByDescending { it.date }
        ).toMutableList() as ArrayList<Conversation>

        showOrHidePlaceholder(conversations.isEmpty())

        try {
            getOrCreateConversationsAdapter().apply {
                updateConversations(sortedConversations)
            }
        } catch (_: Exception) {
        }
    }

    private fun showOrHidePlaceholder(show: Boolean) {
        binding.conversationsFastscroller.beGoneIf(show)
        binding.noConversationsPlaceholder.beVisibleIf(show)
        binding.noConversationsPlaceholder.setTextColor(getProperTextColor())
    }

    private fun handleConversationClick(any: Any) {
        Intent(this, ThreadActivity::class.java).apply {
            val conversation = any as Conversation
            putExtra(THREAD_ID, conversation.threadId)
            putExtra(THREAD_TITLE, conversation.title)
            startActivity(this)
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    fun refreshConversations(@Suppress("unused") event: Events.RefreshConversations) {
        loadUnknownSenderConversations()
    }
}
