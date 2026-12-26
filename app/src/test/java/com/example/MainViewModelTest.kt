package com.example

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import com.example.data.AppDatabase
import com.example.data.AssetRepository
import com.example.viewmodel.MainViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MainViewModelTest {
    private lateinit var database: AppDatabase
    private lateinit var viewModel: MainViewModel
    private val viewModelStore = androidx.lifecycle.ViewModelStore()

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        viewModel = MainViewModel(AssetRepository(database.assetDao()))
        viewModelStore.put("main", viewModel)
    }

    @After
    fun tearDown() {
        viewModelStore.clear()
        database.close()
    }


    @Test
    fun selectedTab_updatesState() {
        viewModel.setSelectedTab(2)
        assertEquals(2, viewModel.selectedTab.value)
    }

    @Test
    fun selectedTab_canReturnToFirstTab() {
        viewModel.setSelectedTab(2)
        viewModel.setSelectedTab(0)
        assertEquals(0, viewModel.selectedTab.value)
    }
}
