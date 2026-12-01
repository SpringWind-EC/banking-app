package com.revature.banking.dao.mongo;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.util.Collection;
import java.util.List;

import org.bson.Document;
import org.bson.conversions.Bson;
import org.mockito.ArgumentCaptor;

import com.mongodb.Function;
import com.mongodb.client.FindIterable;
import com.mongodb.client.MongoIterable;

final class MongoDaoTestSupport {

    private MongoDaoTestSupport() {
    }

    static <T> void stubFindResults(FindIterable<Document> find, MongoIterable<T> mapped,
            List<Document> documents) {
        when(find.sort(any(Bson.class))).thenReturn(find);
        ArgumentCaptor<Function<Document, T>> mapper = ArgumentCaptor.captor();
        when(find.map(mapper.capture())).thenReturn(mapped);
        when(mapped.into(any())).thenAnswer(invocation -> {
            Collection<T> results = invocation.getArgument(0);
            documents.stream().map(mapper.getValue()::apply).forEach(results::add);
            return results;
        });
    }
}
