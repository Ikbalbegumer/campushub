using Microsoft.EntityFrameworkCore;
using RegistrationService.Data;

namespace RegistrationService.Tests;

/// PostgreSQL baglanti adresi ve schema ayarlari (veritabani gerektirmez).
public class DatabaseSetupTests
{
    [Fact]
    public void RenderAdresi_NpgsqlBicimineCevrilir()
    {
        var result = DatabaseSetup.ToNpgsqlConnectionString(
            "postgres://campus_user:p%40ss%3Aword@dpg-abc.frankfurt-postgres.render.com/campushub_db?sslmode=require");

        Assert.Contains("Host=dpg-abc.frankfurt-postgres.render.com", result);
        Assert.Contains("Port=5432", result);
        Assert.Contains("Database=campushub_db", result);
        Assert.Contains("Username=campus_user", result);
        Assert.Contains("Password=p@ss:word", result);
        Assert.Contains("SSL Mode=Require", result);
    }

    [Fact]
    public void HostBicimindekiAdres_DegistirilmedenKullanilir()
    {
        const string cs = "Host=localhost;Database=campushub;Username=u;Password=p";

        Assert.Equal(cs, DatabaseSetup.ToNpgsqlConnectionString(cs));
    }

    [Theory]
    [InlineData("registration")]
    [InlineData("grup4_registration")]
    public void GuvenliSchemaAdi_Kabul(string schema) =>
        Assert.Equal(schema, DatabaseSetup.ValidateSchemaName(schema));

    [Theory]
    [InlineData("Registration")]
    [InlineData("reg; DROP SCHEMA public")]
    [InlineData("")]
    public void GuvensizSchemaAdi_Red(string schema) =>
        Assert.Throws<ArgumentException>(() => DatabaseSetup.ValidateSchemaName(schema));

    [Fact]
    public void PostgresModeli_TabloyuKendiSchemasindaOlusturur()
    {
        var options = new DbContextOptionsBuilder<RegistrationDbContext>()
            .UseNpgsql("Host=localhost;Database=campushub")
            .Options;
        using var db = new RegistrationDbContext(options, new DatabaseSettings("registration"));

        var script = db.Database.GenerateCreateScript();

        Assert.Contains("CREATE TABLE registration.\"Registrations\"", script);
    }
}
