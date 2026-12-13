package com.example.myapplication

import android.os.Bundle
import android.widget.GridView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)
        val root = findViewById<android.view.View>(R.id.main)
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        val courses = listOf(
            GridViewModal("C++", R.drawable.course_cpp),
            GridViewModal("Java", R.drawable.course_java),
            GridViewModal("Android", R.drawable.course_android),
            GridViewModal("Python", R.drawable.course_python),
            GridViewModal("JavaScript", R.drawable.course_javascript)
        )
        findViewById<GridView>(R.id.idGRV).apply {
            adapter = GridRVAdapter(this@MainActivity, courses)
            setOnItemClickListener { _, _, position, _ ->
                Toast.makeText(this@MainActivity, "${courses[position].courseName} selected", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
