package com.example.myapplication

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ImageView
import android.widget.TextView

class GridRVAdapter(context: Context, private val courses: List<GridViewModal>) : BaseAdapter() {
    private val inflater = LayoutInflater.from(context)
    override fun getCount() = courses.size
    override fun getItem(position: Int) = courses[position]
    override fun getItemId(position: Int) = position.toLong()

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val cell = convertView ?: inflater.inflate(R.layout.gridview_item, parent, false).also {
            it.tag = Holder(it.findViewById(R.id.idIVCourse), it.findViewById(R.id.idTVCourse))
        }
        val holder = cell.tag as Holder
        val course = getItem(position)
        holder.image.setImageResource(course.courseImg)
        holder.image.contentDescription = course.courseName
        holder.title.text = course.courseName
        return cell
    }
    private data class Holder(val image: ImageView, val title: TextView)
}
