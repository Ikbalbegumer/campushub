using Microsoft.EntityFrameworkCore;
using Microsoft.EntityFrameworkCore.Infrastructure;
using RegistrationService.Models;

namespace RegistrationService.Data;

public class RegistrationDbContext : DbContext
{
    public RegistrationDbContext(DbContextOptions<RegistrationDbContext> options, DatabaseSettings? settings = null)
        : base(options)
    {
        Schema = settings?.Schema;
    }

    /// Ortak PostgreSQL sunucusunda tablonun durdugu schema (SQLite'ta null)
    public string? Schema { get; }

    public DbSet<Registration> Registrations => Set<Registration>();

    // EF Core modeli onbellege alir; schema'ya gore ayri model tutulsun
    protected override void OnConfiguring(DbContextOptionsBuilder optionsBuilder) =>
        optionsBuilder.ReplaceService<IModelCacheKeyFactory, SchemaModelCacheKeyFactory>();

    protected override void OnModelCreating(ModelBuilder b)
    {
        // Diger gruplarin tablolariyla karismamasi icin kendi schema'miz
        if (Schema is not null)
            b.HasDefaultSchema(Schema);

        b.Entity<Registration>(e =>
        {
            e.HasKey(x => x.Id);
            e.Property(x => x.Status).HasConversion<string>().HasMaxLength(20);
            // Ayni kullanici ayni etkinlige iki kez kayit olamaz
            e.HasIndex(x => new { x.UserId, x.EventId }).IsUnique();
            e.HasIndex(x => x.EventId);
        });
    }

    private sealed class SchemaModelCacheKeyFactory : IModelCacheKeyFactory
    {
        public object Create(DbContext context, bool designTime) =>
            (context.GetType(), (context as RegistrationDbContext)?.Schema, designTime);
    }
}
