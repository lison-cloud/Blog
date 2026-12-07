package by.bsuir.blog.repository.impl;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import by.bsuir.blog.dto.WriterRequest;
import by.bsuir.blog.entities.CountRow;
import by.bsuir.blog.entities.WriterRequestEntity;
import by.bsuir.blog.mapper.EntityManager;
import by.bsuir.blog.mapper.Metadata;
import by.bsuir.blog.mapper.Table;
import by.bsuir.blog.mapper.exception.MapperException;
import by.bsuir.blog.mapper.util.QueryUtils;
import by.bsuir.blog.repository.AbstractBaseRepository;
import by.bsuir.blog.repository.WriterRequestRepository;
import by.bsuir.blog.repository.exception.WriterRequestRepositoryException;

public class WriterRequestRepositoryImpl
                extends AbstractBaseRepository<WriterRequestEntity>
                implements WriterRequestRepository {

        private final Table summaryTable;
        private final Table countTable;

        public WriterRequestRepositoryImpl(EntityManager entityManager, Metadata metadata) {
                super(entityManager, metadata, WriterRequestEntity.class);
                this.summaryTable = metadata.entityTable(WriterRequest.class);
                this.countTable = metadata.entityTable(CountRow.class);
        }

        @Override
        public Optional<WriterRequestEntity> getLatestByUser(long userId) throws WriterRequestRepositoryException {
                try {
                        return Optional.ofNullable(this.entityManager.<WriterRequestEntity>createQuery("SELECT "
                                        + QueryUtils.cols(this.table) + " FROM writer_request WHERE wr_u_id = ?"
                                        + " ORDER BY wr_createdAt DESC, wr_id DESC LIMIT 1;", userId, this.table)
                                        .getSingleResult());
                } catch (MapperException e) {
                        throw new WriterRequestRepositoryException(e);
                }
        }

        @Override
        public Optional<WriterRequestEntity> findForUpdate(long id) throws WriterRequestRepositoryException {
                try {
                        return Optional.ofNullable(this.entityManager.<WriterRequestEntity>createQuery("SELECT "
                                        + QueryUtils.cols(this.table) + " FROM writer_request WHERE wr_id = ? FOR UPDATE;", id,
                                        this.table).getSingleResult());
                } catch (MapperException e) {
                        throw new WriterRequestRepositoryException(e);
                }
        }

        @Override
        public long countWaiting() throws WriterRequestRepositoryException {
                try {
                        CountRow count = this.entityManager.<CountRow>createQuery(
                                        "SELECT COUNT(*) AS total FROM writer_request WHERE wr_status = ?;",
                                        WriterRequest.WAITING, this.countTable).getSingleResult();
                        return count == null ? 0 : count.getTotal();
                } catch (MapperException e) {
                        throw new WriterRequestRepositoryException(e);
                }
        }

        @Override
        public List<WriterRequest> getWaitingPage(long offset, int limit) throws WriterRequestRepositoryException {
                List<Object> values = new ArrayList<>(Arrays.<Object>asList(WriterRequest.WAITING, limit, offset));
                try {
                        // the counts are subqueries per row of the page, by the indexed p_u_id and pc_u_id
                        return this.entityManager.<WriterRequest>createQuery("SELECT wr_id, wr_u_id, u_login, wr_note,"
                                        + " wr_status, wr_reason, wr_createdAt, wr_decidedAt,"
                                        + " (SELECT COUNT(*) FROM post WHERE p_u_id = wr_u_id) AS posts,"
                                        + " (SELECT COUNT(*) FROM post_comment WHERE pc_u_id = wr_u_id) AS comments"
                                        + " FROM writer_request JOIN user ON u_id = wr_u_id WHERE wr_status = ?"
                                        + " ORDER BY wr_createdAt, wr_id LIMIT ? OFFSET ?;", values, this.summaryTable)
                                        .getResultList();
                } catch (MapperException e) {
                        throw new WriterRequestRepositoryException(e);
                }
        }
}
