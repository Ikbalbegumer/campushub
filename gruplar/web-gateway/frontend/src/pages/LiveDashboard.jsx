import { styles } from '../styles';
import { formatAction, formatTimeOnly } from '../utils/format';
import { WS_URL } from '../api/client';

export default function LiveDashboard({
  eventInterest,
  getEventTitle,
  handleResetLiveStats,
  handleStartLiveStream,
  handleStopLiveStream,
  isStreaming,
  liveEvents,
  liveStats,
  wsStatus,
}) {
  const topEvents = Object.entries(eventInterest)
    .sort(([, a], [, b]) => b.total - a.total)
    .slice(0, 5);
  const highest = topEvents[0]?.[1].total || 1;

  return (
    <div style={styles.sectionStack}>
      <section style={styles.card}>
        <div style={styles.cardHeader}>
          <div>
            <h2 style={styles.h2}>Canlı Etkinlik ve Aktivite Paneli</h2>
            <div style={styles.mutedSmall}>
              Bağlantı Durumu: <strong>{wsStatus}</strong> • Akış:{' '}
              <strong>{isStreaming ? 'Aktif' : 'Durduruldu'}</strong> • Kaynak: <code>{WS_URL}</code>
            </div>
          </div>

          <div style={styles.navRow}>
            <button style={styles.primaryBtn} onClick={handleStartLiveStream}>
              Canlı Akışı Başlat
            </button>
            <button style={styles.secondaryBtn} onClick={handleStopLiveStream}>
              Durdur
            </button>
            <button style={styles.dangerBtn} onClick={handleResetLiveStats}>
              Sayaçları Sıfırla
            </button>
          </div>
        </div>

        <p style={styles.mutedSmall}>
          Sitede o an neler olduğunu gösterir: hangi etkinliğe bakılıyor, kim kaydoluyor. Buradaki hareketler
          hazır bir veri setinden üretilen <strong>simülasyondur</strong>, gerçek kayıtları değiştirmez.
        </p>

        <div style={styles.statsGrid}>
          <div style={styles.statBox}>
            <div style={styles.statLabel}>İşlenen Toplam Olay</div>
            <div style={styles.statValue}>{liveStats.total}</div>
          </div>
          <div style={styles.statBox}>
            <div style={styles.statLabel}>Saniyedeki Olay</div>
            <div style={styles.statValue}>{liveStats.eventsPerSec}</div>
          </div>
          <div style={styles.statBox}>
            <div style={styles.statLabel}>Görüntüleme</div>
            <div style={styles.statValue}>{liveStats.VIEW}</div>
          </div>
          <div style={styles.statBox}>
            <div style={styles.statLabel}>Tıklama</div>
            <div style={styles.statValue}>{liveStats.CLICK}</div>
          </div>
          <div style={styles.statBox}>
            <div style={styles.statLabel}>Kayıt</div>
            <div style={styles.statValue}>{liveStats.REGISTER}</div>
          </div>
          <div style={styles.statBox}>
            <div style={styles.statLabel}>İptal</div>
            <div style={styles.statValue}>{liveStats.CANCEL}</div>
          </div>
        </div>
      </section>

      {topEvents.length > 0 && (
        <section style={styles.card}>
          <div style={styles.cardHeader}>
            <h3 style={styles.h2}>En Çok İlgi Gören Etkinlikler</h3>
          </div>
          <div style={styles.stackList}>
            {topEvents.map(([eventId, counts]) => (
              <div key={eventId}>
                <div style={styles.itemRowBetween}>
                  <strong>{getEventTitle(eventId)}</strong>
                  <span style={styles.mutedSmall}>
                    {counts.total} hareket • {counts.REGISTER} kayıt
                  </span>
                </div>
                <div style={{ height: '0.5rem', borderRadius: '0.25rem', backgroundColor: '#e2e8f0' }}>
                  <div
                    style={{
                      width: `${(counts.total / highest) * 100}%`,
                      height: '100%',
                      borderRadius: '0.25rem',
                      backgroundColor: '#1d4ed8',
                    }}
                  />
                </div>
              </div>
            ))}
          </div>
        </section>
      )}

      <section style={styles.card}>
        <div style={styles.cardHeader}>
          <h3 style={styles.h2}>Son Canlı İşlemler ({liveEvents.length})</h3>
        </div>

        {liveEvents.length === 0 ? (
          <p style={styles.emptyText}>
            Henüz canlı olay akışı başlamadı. Verileri görmek için <strong>Canlı Akışı Başlat</strong> butonuna
            tıklayın.
          </p>
        ) : (
          <div style={styles.liveGrid}>
            {liveEvents.map((ev) => (
              <div key={ev.id} style={styles.itemCard}>
                <div style={styles.itemRowBetween}>
                  <span style={styles.liveRowText}>
                    <strong style={styles.liveTime}>{formatTimeOnly(ev.timestamp)}</strong>
                    Kullanıcı #{ev.userId} → <strong>{getEventTitle(ev.eventId)}</strong>
                  </span>
                  <span style={styles.actionTag}>{formatAction(ev.action)}</span>
                </div>
              </div>
            ))}
          </div>
        )}
      </section>
    </div>
  );
}
