package com.huddle.repository;

import com.huddle.entity.Song;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface SongRepository extends JpaRepository<Song, UUID> {

    /** The pattern must be lower case, with '!' escaping any literal wildcard. */
    @Query("""
            select s from Song s
            where s.active = true
              and (lower(s.title) like :pattern escape '!'
                   or lower(s.artist) like :pattern escape '!')
            order by lower(s.title), s.id
            """)
    List<Song> search(@Param("pattern") String pattern, Limit limit);
}