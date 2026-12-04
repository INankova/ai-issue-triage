package io.github.inankova.triage.issues;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/**
 * Read access to synced issues. It extends the bare {@link Repository} rather than {@code JpaRepository}, so it
 * exposes only the queries declared here and no save or delete methods: {@link IssueWriter} does the writing.
 */
public interface IssueRepository extends Repository<Issue, Long> {

    /** Finds an issue by its id in this database, such as the one in a job's payload (P6.3). */
    Optional<Issue> findById(Long id);

    /** Finds an issue by its repository and number, such as {@code spring-projects/spring-boot} #101. */
    Optional<Issue> findByRepoAndNumber(String repo, int number);

    /** All stored issues of a repository, for building the evaluation datasets (P2.3). */
    List<Issue> findByRepo(String repo);

    /** The stored issues of a repository with these numbers, for loading a dataset's text (P2.6). */
    List<Issue> findByRepoAndNumberIn(String repo, Collection<Integer> numbers);

    /** The issues with these ids, in no particular order, for loading one batch of the embedding backfill (P5.2). */
    List<Issue> findByIdIn(Collection<Long> ids);

    /**
     * The id and content hash of every stored issue of a repository, lowest id first (P5.2). The constructor expression
     * ({@code select new …}) fills a record instead of loading whole entities, so the text isn't read.
     */
    @Query("""
            select new io.github.inankova.triage.issues.IssueContentHash(i.id, i.contentHash)
            from Issue i where i.repo = :repo order by i.id""")
    List<IssueContentHash> findContentHashes(String repo);

    /**
     * The latest GitHub {@code updated_at} stored for a repository, or empty if none of its issues are stored yet.
     * An incremental sync asks GitHub for everything updated since then.
     */
    @Query("select max(i.updatedAt) from Issue i where i.repo = :repo")
    Optional<Instant> findNewestUpdatedAt(String repo);

    /**
     * Issues of a repository that maintainers marked as duplicates, by the {@code status: duplicate} label or by
     * closing them with the reason {@code duplicate} (EVALUATION §2.3). Native SQL, because JPQL has no operator for
     * "this array contains that value".
     */
    @Query(value = """
                    SELECT * FROM issue
                    WHERE repo = :repo AND ('status: duplicate' = ANY (labels) OR state_reason = 'duplicate')
                    ORDER BY number
                    """, nativeQuery = true)
    List<Issue> findDuplicates(String repo);
}
