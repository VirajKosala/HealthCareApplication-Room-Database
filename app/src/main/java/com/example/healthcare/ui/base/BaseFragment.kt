package com.example.healthcare.ui.base

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.annotation.LayoutRes
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import com.example.healthcare.R

/**
 * Base fragment that provides common functionality for all fragments
 */
abstract class BaseFragment : Fragment() {
    
    @get:LayoutRes
    abstract val layoutRes: Int
    
    open val titleRes: Int = R.string.app_name
    
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(layoutRes, container, false)
    }
    
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        updateToolbar()
    }
    
    protected fun updateToolbar() {
        (activity as? AppCompatActivity)?.supportActionBar?.apply {
            title = getString(titleRes)
            setDisplayHomeAsUpEnabled(false)
            setDisplayShowHomeEnabled(false)
        }
    }
    
    protected fun setToolbarTitle(title: String) {
        (activity as? AppCompatActivity)?.supportActionBar?.title = title
    }
    
    protected fun showBackButton(show: Boolean) {
        (activity as? AppCompatActivity)?.supportActionBar?.apply {
            setDisplayHomeAsUpEnabled(show)
            setDisplayShowHomeEnabled(show)
        }
    }
}

