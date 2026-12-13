using Microsoft.EntityFrameworkCore;
using Npgsql;
using RegistrationService.Data;
using RegistrationService.Dtos;
using RegistrationService.Exceptions;
using RegistrationService.Models;
using RegistrationService.Repositories;
using RegistrationService.Services;
using RegistrationService.Tests.Fakes;

namespace RegistrationService.Tests;

/// TEST_DATABASE_URL tanimli degilse atlanir. CI'da GitHub Actions bir PostgreSQL container'i acip bu testleri calistirir.
public sealed class PostgresFactAttribute : FactAttribute
{
    public PostgresFactAttribute()
    {
        if (string.IsNullOrWhiteSpace(Environment.GetEnvironmentVariable("TEST_DATABASE_URL")))
            Skip = "TEST_DATABASE_URL tanimli degil (PostgreSQL testleri CI'da calisir).";
    }
}

/// Ortak PostgreSQL sunucusundaki davranis: kendi schema'si, es zamanli kayit, cift kayit.
/// Her test kendi rastgele schema'sini kullanir ve sonunda siler.
public sealed class PostgresTests : IDisposable
{
    private readonly string _connectionString;
    private readonly string _schema = "test_" + Guid.NewGuid().ToString("N")[..12];
    private readonly string _otherSchema = "other_" + Guid.NewGuid().ToString("N")[..12];

    public PostgresTests()
    {
        var url = Environment.GetEnvironmentVariable("TEST_DATABASE_URL");
        _connectionString = string.IsNullOrWhiteSpace(url) ? "" : DatabaseSetup.ToNpgsqlConnectionString(url);
    }

    private RegistrationDbContext NewContext() => new(
        new DbContextOptionsBuilder<RegistrationDbContext>().UseNpgsql(_connectionString).Options,
        new DatabaseSettings(_schema));

    private void Execute(string sql)
    {
        using var conn = new NpgsqlConnection(_connectionString);
        conn.Open();
        using var cmd = new NpgsqlCommand(sql, conn);
        cmd.ExecuteNonQuery();
    }

    public void Dispose()
    {
        if (_connectionString.Length == 0) return;
        Execute($"DROP SCHEMA IF EXISTS \"{_schema}\" CASCADE; DROP SCHEMA IF EXISTS \"{_otherSchema}\" CASCADE;");
    }

    [PostgresFact]
    public async Task BaskaGrubunTablolariVarken_KendiTablomuzOlusur()
    {
        // Ortak veritabaninda baska bir grubun tablosu zaten var (EnsureCreated burada hicbir sey yapmazdi)
        Execute($"CREATE SCHEMA \"{_otherSchema}\"; CREATE TABLE \"{_otherSchema}\".users (id serial PRIMARY KEY);");

        await using (var ctx = NewContext())
        {
            DatabaseSetup.Initialize(ctx);
            DatabaseSetup.Initialize(ctx); // ikinci calistirma hata vermemeli
        }

        await using var check = NewContext();
        Assert.Equal(0, await check.Registrations.CountAsync());
    }

    private async Task<string> RegisterInParallel(FakeEventClient events, int userId, int eventId) =>
        await Task.Run(async () =>
        {
            await using var ctx = NewContext();
            var service = new RegistrationAppService(new RegistrationRepository(ctx), events);
            try
            {
                return (await service.RegisterAsync(new CreateRegistrationRequest { UserId = userId, EventId = eventId })).Status;
            }
            catch (ConflictException ex)
            {
                return ex.Code;
            }
        });

    [PostgresFact]
    public async Task KapasiteBirken_OnKisiAyniAnda_SadeceBiriKayitOlur()
    {
        await using (var ctx = NewContext()) DatabaseSetup.Initialize(ctx);
        var events = new FakeEventClient().WithEvent(7, capacity: 1);

        var results = await Task.WhenAll(Enumerable.Range(1, 10).Select(userId => RegisterInParallel(events, userId, 7)));

        Assert.Single(results, s => s == "REGISTERED");
        Assert.Equal(9, results.Count(s => s == "EVENT_FULL"));
    }

    [PostgresFact]
    public async Task AyniKullaniciAyniAnda_BesKezIstek_TekKayitOlusur()
    {
        await using (var ctx = NewContext()) DatabaseSetup.Initialize(ctx);
        var events = new FakeEventClient().WithEvent(31, capacity: 100);

        var results = await Task.WhenAll(Enumerable.Range(1, 5).Select(_ => RegisterInParallel(events, 42, 31)));

        Assert.Single(results, s => s == "REGISTERED");
        Assert.Equal(4, results.Count(s => s == "ALREADY_REGISTERED"));
    }

    [PostgresFact]
    public async Task UniqueIndexIhlali_409Olur()
    {
        await using (var ctx = NewContext()) DatabaseSetup.Initialize(ctx);
        await using (var ctx = NewContext())
            await new RegistrationRepository(ctx).AddAsync(new Registration { UserId = 1, EventId = 1 });

        await using var second = NewContext();
        var ex = await Assert.ThrowsAsync<ConflictException>(() =>
            new RegistrationRepository(second).AddAsync(new Registration { UserId = 1, EventId = 1 }));

        Assert.Equal("ALREADY_REGISTERED", ex.Code);
    }
}
