package org.dustyroom.support.storage;

import lombok.Value;

@Value
final class DatabaseVersions {
    int reader;
    int library;
}
