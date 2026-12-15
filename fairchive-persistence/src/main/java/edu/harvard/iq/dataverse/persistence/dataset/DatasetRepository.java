package edu.harvard.iq.dataverse.persistence.dataset;

import static java.lang.Math.max;
import static java.time.Instant.now;
import static javax.persistence.TemporalType.TIMESTAMP;

import java.sql.Timestamp;
import java.util.Date;
import java.util.List;

import javax.ejb.EJBException;
import javax.ejb.Singleton;

import edu.harvard.iq.dataverse.persistence.JpaRepository;

@Singleton
public class DatasetRepository extends JpaRepository<Long, Dataset> {

    // -------------------- CONSTRUCTORS --------------------

    public DatasetRepository() {
        super(Dataset.class);
    }

    // -------------------- LOGIC --------------------

    public List<Dataset> findByOwnerId(Long ownerId) {
        return createQuery(
                "SELECT o FROM Dataset o WHERE o.owner.id=:ownerId")
                .setParameter("ownerId", ownerId)
                .getResultList();
    }

    public List<Long> findIdsByOwnerId(Long ownerId) {
        return this.em.createQuery(
                "SELECT o.id FROM Dataset o WHERE o.owner.id=:ownerId",
                Long.class)
                .setParameter("ownerId", ownerId)
                .getResultList();
    }

    /**
     * Finds the ids of all the datasets, local and harvested, published
     * or not, in ascending order.
     */
    public List<Long> findAllIds() {
        return this.em.createQuery("SELECT o.id FROM Dataset o ORDER BY o.id", Long.class)
                .getResultList();
    }

    public List<Long> findIdsByNullHarvestedFrom() {
        return this.em.createQuery(
                "SELECT o.id FROM Dataset o WHERE o.harvestedFrom IS null ORDER BY o.id",
                Long.class)
                .getResultList();
    }

    public List<Dataset> findByNonRegisteredIdentifier() {
        return createQuery(
                "SELECT o FROM Dataset o WHERE o.dtype = 'Dataset'" +
                        " AND o.identifierRegistered = false AND o.harvestedFrom IS NULL ")
                .getResultList();
    }

    public List<Dataset> findAllOrderedById() {
        return createQuery("select object(o) from Dataset as o order by o.id")
                .getResultList();
    }

    public List<Long> findAllLocalDatasetIds() {
        return this.em.createQuery(
                "SELECT o.id FROM Dataset o WHERE o.harvestedFrom IS null ORDER BY o.id",
                Long.class)
                .getResultList();
    }

    public List<Dataset> findNotIndexedAfterEmbargo() {
        return createQuery(
                "select d from Dataset d, DvObject o " +
                        "where d.id = o.id and d.embargoDate < :actualTimestamp and d.embargoDate > o.indexTime")
                .setParameter("actualTimestamp", Timestamp.from(now()))
                .getResultList();
    }

    public List<Long> findAllOrSubset(final long numPartitions,
            final long partitionId) {
        return this.em.createQuery(
                "SELECT o.id FROM Dataset o " +
                        "WHERE MOD( o.id, :numPartitions) = :partitionId " +
                        "ORDER BY o.id",
                Long.class)
                .setParameter("numPartitions", max(numPartitions, 1))
                .setParameter("partitionId", partitionId)
                .getResultList();
    }

    public List<Long> findAllOrSubsetSkippingIndexed(final long numPartitions,
            final long partitionId) {
        return this.em.createQuery(
                "SELECT o.id FROM Dataset o " +
                "WHERE MOD( o.id, :numPartitions) = :partitionId AND o.indexTime is null " +
                "ORDER BY o.id",
                Long.class)
                .setParameter("numPartitions", max(numPartitions, 1))
                .setParameter("partitionId", partitionId)
                .getResultList();
    }

    public boolean isIdentifierLocallyUnique(final String identifier,
            final Dataset dataset) {
        return this.em.createQuery(
                "SELECT d FROM Dataset d " +
                "WHERE d.identifier=:id AND d.protocol=:protocol AND d.authority=:authority")
                .setParameter("id", identifier)
                .setParameter("authority", dataset.getAuthority())
                .setParameter("protocol", dataset.getProtocol())
                .getResultList().isEmpty();
    }

    public void assignThumbnail(final Long datasetId, final Long datafileId) {
        try {
            this.em.createNativeQuery("UPDATE dataset SET thumbnailfile_id="
                    + datasetId + " WHERE id=" + datasetId)
                    .executeUpdate();
        } catch (final Exception e) {
            // it's ok to just ignore...
        }
    }

    public void updateAllLastChangeForExporterTime() {
        this.em.createQuery(
                "UPDATE Dataset ds SET ds.lastChangeForExporterTime=:date " +
                        "WHERE ds.harvestedFrom IS NULL")
                .setParameter("date", new Date(), TIMESTAMP)
                .executeUpdate();
    }
    
    /**
     * The datasets harvested by a client, each reduced to what a re-harvest
     * compares with the source: id, harvest identifier and the source's
     * update time.
     */
    public List<HarvestedDatasetState> findHarvestedDatasetStates(final Long harvestingClientId) {
        return this.em.createQuery(
                "SELECT NEW edu.harvard.iq.dataverse.persistence.dataset.HarvestedDatasetState("
                        + "d.id, d.harvestIdentifier, d.harvestSourceUpdateTime) "
                        + "FROM Dataset d WHERE d.harvestedFrom.id = :id",
                HarvestedDatasetState.class)
                .setParameter("id", harvestingClientId)
                .getResultList();
    }

    public Dataset getDatasetByHarvestInfo(final Long dataverseId,
            final String harvestIdentifier) {
        final List<Dataset> list = createQuery(
                "SELECT d FROM Dataset d, DvObject o " +
                "WHERE d.id = o.id AND o.owner.id = :dataverseId " +
                	"and d.harvestIdentifier = :harvestIdentifier")
                .setParameter("dataverseId", dataverseId)
                .setParameter("harvestIdentifier", harvestIdentifier)
        		.getResultList();

        if (list.size() > 1) {
            throw new EJBException("More than one dataset found in the dataverse (id= "
                    + dataverseId + "), with harvestIdentifier= "
                    + harvestIdentifier);
        }
        return list.size() == 1 ? list.get(0) : null;
    }
}
