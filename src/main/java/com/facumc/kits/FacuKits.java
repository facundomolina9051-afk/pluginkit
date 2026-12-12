package com.facumc.kits;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class FacuKits extends JavaPlugin implements CommandExecutor {

    // Guarda cooldowns por Jugador -> "mundoDestino:nombreKit" -> Timestamp
    private final Map<UUID, Map<String, Long>> cooldowns = new HashMap<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        registrarComando("kit");
        registrarComando("kits");
        registrarComando("crearkit");
        registrarComando("jtkit");
        registrarComando("facukit");
        getLogger().info("FacuKits activado correctamente!");
    }

    private void registrarComando(String nombre) {
        PluginCommand comando = getCommand(nombre);
        if (comando != null) {
            comando.setExecutor(this);
        } else {
            getLogger().warning("El comando '" + nombre + "' no está registrado en plugin.yml");
        }
    }

    /**
     * Obtiene el mundo principal al que pertenece el mundo actual.
     * Si el mundo está juntado con otro, devuelve el mundo destino.
     */
    private String obtenerMundoEfectivo(String mundoActual) {
        String mundo = mundoActual.toLowerCase();
        String destino = getConfig().getString("mundos-juntos." + mundo);
        return (destino != null && !destino.isEmpty()) ? destino.toLowerCase() : mundo;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        String cmd = command.getName().toLowerCase();

        // Comando /facukit reload (Se puede usar en consola o juego)
        if (cmd.equals("facukit")) {
            if (!sender.hasPermission("facukits.admin")) {
                sender.sendMessage(Component.text("No tienes permiso para usar este comando.", NamedTextColor.RED));
                return true;
            }
            if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
                reloadConfig();
                sender.sendMessage(Component.text("¡Configuración de FacuKits recargada correctamente!", NamedTextColor.GREEN));
                return true;
            }
            sender.sendMessage(Component.text("Uso correcto: /facukit reload", NamedTextColor.RED));
            return true;
        }

        // Comando /jtkit <mundo_a_juntar> <mundo_destino> (Se puede usar en consola o juego)
        if (cmd.equals("jtkit")) {
            if (!sender.hasPermission("facukits.admin")) {
                sender.sendMessage(Component.text("No tienes permiso para usar este comando.", NamedTextColor.RED));
                return true;
            }
            if (args.length != 2) {
                sender.sendMessage(Component.text("Uso correcto: /jtkit <mundo_a_juntar> <mundo_destino>", NamedTextColor.RED));
                return true;
            }
            String mundoOrigen = args[0].toLowerCase();
            String mundoDestino = obtenerMundoEfectivo(args[1].toLowerCase());

            if (mundoOrigen.equals(mundoDestino)) {
                sender.sendMessage(Component.text("No puedes juntar un mundo consigo mismo.", NamedTextColor.RED));
                return true;
            }

            getConfig().set("mundos-juntos." + mundoOrigen, mundoDestino);
            saveConfig();

            sender.sendMessage(Component.text("¡Listo! Ahora los kits de ", NamedTextColor.GREEN)
                    .append(Component.text(mundoOrigen, NamedTextColor.YELLOW))
                    .append(Component.text(" están juntados con ", NamedTextColor.GREEN))
                    .append(Component.text(mundoDestino, NamedTextColor.YELLOW))
                    .append(Component.text(".", NamedTextColor.GREEN)));
            return true;
        }

        // Los siguientes comandos requieren ser un jugador
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Este comando solo puede usarse dentro del juego.", NamedTextColor.RED));
            return true;
        }

        String mundoEfectivo = obtenerMundoEfectivo(player.getWorld().getName());

        // Comando /crearkit <nombre> <cooldown_segundos>
        if (cmd.equals("crearkit")) {
            if (!player.hasPermission("facukits.admin")) {
                player.sendMessage(Component.text("No tienes permiso para crear kits.", NamedTextColor.RED));
                return true;
            }
            if (args.length != 2) {
                player.sendMessage(Component.text("Uso correcto: /crearkit <nombre> <cooldown_segundos>", NamedTextColor.RED));
                return true;
            }

            String nombreKit = args[0].toLowerCase();
            long segundos;
            try {
                segundos = Long.parseLong(args[1]);
                if (segundos < 0) throw new NumberFormatException();
            } catch (NumberFormatException e) {
                player.sendMessage(Component.text("El cooldown debe ser un número válido en segundos (ej. 3600).", NamedTextColor.RED));
                return true;
            }

            List<ItemStack> items = new ArrayList<>();
            for (ItemStack item : player.getInventory().getContents()) {
                if (item != null && !item.getType().isAir()) {
                    items.add(item.clone());
                }
            }

            if (items.isEmpty()) {
                player.sendMessage(Component.text("Tu inventario está vacío. Agrega ítems antes de crear el kit.", NamedTextColor.RED));
                return true;
            }

            String ruta = "kits." + mundoEfectivo + "." + nombreKit;
            getConfig().set(ruta + ".cooldown", segundos);
            getConfig().set(ruta + ".items", items);
            saveConfig();

            player.sendMessage(Component.text("Kit ", NamedTextColor.GREEN)
                    .append(Component.text(nombreKit, NamedTextColor.YELLOW))
                    .append(Component.text(" creado para el grupo de mundos ", NamedTextColor.GREEN))
                    .append(Component.text(mundoEfectivo, NamedTextColor.AQUA))
                    .append(Component.text(" (" + segundos + "s de espera).", NamedTextColor.GREEN)));
            return true;
        }

        // Comando /kits
        if (cmd.equals("kits")) {
            ConfigurationSection seccion = getConfig().getConfigurationSection("kits." + mundoEfectivo);
            if (seccion == null || seccion.getKeys(false).isEmpty()) {
                player.sendMessage(Component.text("No hay kits configurados para este mundo (" + mundoEfectivo + ").", NamedTextColor.YELLOW));
                return true;
            }

            Set<String> listaKits = seccion.getKeys(false);
            player.sendMessage(Component.text("Kits disponibles (" + mundoEfectivo + "): ", NamedTextColor.GOLD)
                    .append(Component.text(String.join(", ", listaKits), NamedTextColor.WHITE)));
            return true;
        }

        // Comando /kit <nombre>
        if (cmd.equals("kit")) {
            if (args.length != 1) {
                player.sendMessage(Component.text("Uso correcto: /kit <nombre>", NamedTextColor.RED));
                return true;
            }

            String nombreKit = args[0].toLowerCase();
            String ruta = "kits." + mundoEfectivo + "." + nombreKit;

            if (!getConfig().contains(ruta)) {
                player.sendMessage(Component.text("El kit '" + nombreKit + "' no existe en este mundo.", NamedTextColor.RED));
                return true;
            }

            String permiso = "facukits.kit." + mundoEfectivo + "." + nombreKit;
            if (!player.hasPermission(permiso) && !player.hasPermission("facukits.admin")) {
                player.sendMessage(Component.text("No tienes permiso para reclamar este kit (" + permiso + ").", NamedTextColor.RED));
                return true;
            }

            long cooldownSegundos = getConfig().getLong(ruta + ".cooldown", 0);
            String claveCooldown = mundoEfectivo + ":" + nombreKit;
            Map<String, Long> jugadorCooldowns = cooldowns.computeIfAbsent(player.getUniqueId(), k -> new HashMap<>());

            if (!player.hasPermission("facukits.admin") && jugadorCooldowns.containsKey(claveCooldown)) {
                long finCooldown = jugadorCooldowns.get(claveCooldown);
                long ahora = System.currentTimeMillis();
                if (ahora < finCooldown) {
                    long restantes = (finCooldown - ahora) / 1000;
                    player.sendMessage(Component.text("Debes esperar " + restantes + " segundos para volver a reclamar este kit.", NamedTextColor.RED));
                    return true;
                }
            }

            List<?> listaCruda = getConfig().getList(ruta + ".items");
            if (listaCruda != null) {
                for (Object obj : listaCruda) {
                    if (obj instanceof ItemStack item) {
                        HashMap<Integer, ItemStack> sobrantes = player.getInventory().addItem(item.clone());
                        for (ItemStack sobrante : sobrantes.values()) {
                            player.getWorld().dropItemNaturally(player.getLocation(), sobrante);
                        }
                    }
                }
            }

            if (cooldownSegundos > 0) {
