package com.calima.search.worker.hz;

import com.hazelcast.nio.ObjectDataInput;
import com.hazelcast.nio.ObjectDataOutput;
import com.hazelcast.nio.serialization.DataSerializable;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * The postings of one term in design B: book IDs in ascending order and their term frequencies.
 * It is the value of the {@code postings} map, so it lives on the cluster member that owns the
 * term's partition, with a backup copy on another member.
 */
public final class PostingList implements DataSerializable {

    private int[] books = new int[0];
    private int[] frequencies = new int[0];

    public PostingList() {
    }

    /** Sets the frequency of one book; setting the same value again changes nothing. */
    public PostingList with(int bookId, int frequency) {
        int at = Arrays.binarySearch(books, bookId);
        if (at >= 0) {
            frequencies[at] = frequency;
            return this;
        }
        int insert = -at - 1;
        int[] newBooks = new int[books.length + 1];
        int[] newFrequencies = new int[books.length + 1];
        System.arraycopy(books, 0, newBooks, 0, insert);
        System.arraycopy(frequencies, 0, newFrequencies, 0, insert);
        newBooks[insert] = bookId;
        newFrequencies[insert] = frequency;
        System.arraycopy(books, insert, newBooks, insert + 1, books.length - insert);
        System.arraycopy(frequencies, insert, newFrequencies, insert + 1, books.length - insert);
        books = newBooks;
        frequencies = newFrequencies;
        return this;
    }

    public Map<Integer, Integer> asMap() {
        Map<Integer, Integer> map = new HashMap<>(books.length * 2);
        for (int i = 0; i < books.length; i++) {
            map.put(books[i], frequencies[i]);
        }
        return map;
    }

    public int size() {
        return books.length;
    }

    @Override
    public void writeData(ObjectDataOutput out) throws IOException {
        out.writeIntArray(books);
        out.writeIntArray(frequencies);
    }

    @Override
    public void readData(ObjectDataInput in) throws IOException {
        books = in.readIntArray();
        frequencies = in.readIntArray();
    }
}
